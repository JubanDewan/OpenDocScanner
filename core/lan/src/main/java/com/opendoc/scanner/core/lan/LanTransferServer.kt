package com.opendoc.scanner.core.lan

import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.io.FileInputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlin.random.Random

data class LanDocumentSummary(
    val id: String,
    val title: String,
    val pageCount: Int,
    val updatedLabel: String
)

class LanTransferServer(
    private val port: Int,
    val sessionPin: String = (100000..999999).random(Random).toString(),
    private val listDocuments: () -> List<LanDocumentSummary>,
    private val buildPdfForDocument: (String) -> File?,
    private val onFileUploaded: (fileName: String, tempFile: File) -> Boolean,
    private val onTransferEvent: (String) -> Unit
) {
    private val httpd = object : NanoHTTPD(port) {
        override fun serve(session: IHTTPSession): Response = handleRequest(session)
    }

    fun startPortal() {
        httpd.start()
    }

    fun stopPortal() {
        httpd.stop()
    }

    private fun handleRequest(session: NanoHTTPD.IHTTPSession): NanoHTTPD.Response {
        val uri = session.uri.orEmpty()
        val pinParam = session.parms["pin"] ?: session.headers["x-opendoc-pin"]

        if (pinParam != sessionPin) {
            if (uri == "/" || uri.isEmpty()) {
                return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK, "text/html; charset=utf-8", renderPinGateHtml())
            }
            return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.FORBIDDEN, NanoHTTPD.MIME_PLAINTEXT, "Invalid session PIN.")
        }

        return when {
            uri == "/" || uri.isEmpty() -> {
                val docs = listDocuments()
                NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK, "text/html; charset=utf-8", renderPortalHtml(docs))
            }

            uri.startsWith("/download/") -> {
                val docId = uri.removePrefix("/download/").trim()
                val pdf = buildPdfForDocument(docId)
                if (pdf == null || !pdf.exists()) {
                    NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.NOT_FOUND, NanoHTTPD.MIME_PLAINTEXT, "Document not found.")
                } else {
                    onTransferEvent("Downloaded PDF: ${pdf.name}")
                    val resp = NanoHTTPD.newFixedLengthResponse(
                        NanoHTTPD.Response.Status.OK,
                        "application/pdf",
                        FileInputStream(pdf),
                        pdf.length()
                    )
                    resp.addHeader("Content-Disposition", "attachment; filename=\"${pdf.name}\"")
                    resp
                }
            }

            uri == "/upload" && session.method == NanoHTTPD.Method.POST -> {
                val files = mutableMapOf<String, String>()
                runCatching { session.parseBody(files) }
                val tmpPath = files["file"]
                val origName = session.parms["file"] ?: "upload_${System.currentTimeMillis()}.bin"
                if (tmpPath != null) {
                    val ok = onFileUploaded(origName, File(tmpPath))
                    if (ok) {
                        onTransferEvent("Received from PC: $origName")
                        val resp = NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.REDIRECT, NanoHTTPD.MIME_PLAINTEXT, "Uploaded")
                        resp.addHeader("Location", "/?pin=$sessionPin")
                        return resp
                    }
                }
                NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.BAD_REQUEST, NanoHTTPD.MIME_PLAINTEXT, "Upload failed.")
            }

            else -> NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.NOT_FOUND, NanoHTTPD.MIME_PLAINTEXT, "Not found")
        }
    }

    private fun renderPinGateHtml(): String = """<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>OpenDoc Scanner LAN Portal</title>
<style>
body{margin:0;background:#F7F5F0;color:#161922;font-family:system-ui,-apple-system,sans-serif;display:flex;min-height:100vh;align-items:center;justify-content:center;padding:20px}
.card{background:#fff;border:1px solid #DDD8CE;border-radius:12px;padding:28px;max-width:380px;width:100%}
h1{font-size:20px;margin:0 0 8px}p{color:#4E5668;font-size:14px;margin:0 0 18px}
input{width:100%;box-sizing:border-box;padding:12px;border:1px solid #C5BEB2;border-radius:10px;font-size:18px;letter-spacing:4px;font-family:monospace}
button{margin-top:12px;width:100%;padding:12px;background:#3B4F8C;color:#fff;border:0;border-radius:10px;font-weight:600;font-size:15px;cursor:pointer}
</style></head><body><div class="card"><h1>OpenDoc Scanner</h1><p>Enter the 6-digit PIN shown on your phone to browse local documents over Wi-Fi.</p>
<form method="get" action="/"><input name="pin" maxlength="6" placeholder="000000" required><button type="submit">Connect to Device</button></form></div></body></html>"""

    private fun renderPortalHtml(docs: List<LanDocumentSummary>): String {
        val rows = if (docs.isEmpty()) {
            "<p class='muted'>No documents available yet. Scan a document on your phone or upload below.</p>"
        } else {
            docs.joinToString("") { d ->
                """<div class="row"><div><div class="title">${escapeHtml(d.title)}</div><div class="meta">${d.pageCount} pages | ${escapeHtml(d.updatedLabel)}</div></div><a class="btn" href="/download/${escapeHtml(d.id)}?pin=$sessionPin">Download PDF</a></div>"""
            }
        }
        return """<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>OpenDoc Scanner - Local Wi-Fi Transfer</title>
<style>
body{margin:0;background:#F7F5F0;color:#161922;font-family:system-ui,-apple-system,sans-serif;padding:24px}
.wrap{max-width:760px;margin:0 auto}
header{display:flex;justify-content:space-between;align-items:center;border-bottom:1px solid #DDD8CE;padding-bottom:16px;margin-bottom:20px}
h1{font-size:22px;margin:0}.muted{color:#4E5668;font-size:13px}
.card{background:#fff;border:1px solid #DDD8CE;border-radius:12px;padding:18px;margin-bottom:16px}
.row{display:flex;justify-content:space-between;align-items:center;padding:12px 0;border-bottom:1px solid #EFECE5;gap:12px}
.row:last-child{border-bottom:0}.title{font-weight:600}.meta{color:#4E5668;font-size:12px;font-family:monospace;margin-top:2px}
.btn{display:inline-block;padding:10px 14px;background:#3B4F8C;color:#fff;text-decoration:none;border-radius:10px;font-size:13px;font-weight:600;border:0;cursor:pointer}
</style></head><body><div class="wrap">
<header><div><h1>OpenDoc Scanner</h1><div class="muted">100% Local Wi-Fi LAN Transfer (Zero Cloud)</div></div><div class="meta">PIN Verified</div></header>
<div class="card"><h2 style="margin-top:0;font-size:16px">Send File from PC to Phone</h2>
<form method="post" action="/upload?pin=$sessionPin" enctype="multipart/form-data">
<input type="file" name="file" accept=".pdf,image/*,.txt,.md" required>
<button class="btn" type="submit" style="margin-left:8px">Upload to Phone</button></form></div>
<div class="card"><h2 style="margin-top:0;font-size:16px">Device Documents (Zero-Watermark PDF)</h2>$rows</div>
</div></body></html>"""
    }

    private fun escapeHtml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    companion object {
        fun resolveLocalIpv4Address(): String {
            runCatching {
                val ifaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
                while (ifaces.hasMoreElements()) {
                    val iface = ifaces.nextElement()
                    if (!iface.isUp || iface.isLoopback) continue
                    val addrs = iface.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addr = addrs.nextElement()
                        if (addr is Inet4Address && !addr.isLoopbackAddress) {
                            return addr.hostAddress ?: continue
                        }
                    }
                }
            }
            return "127.0.0.1"
        }
    }
}
