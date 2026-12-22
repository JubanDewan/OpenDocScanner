package com.opendoc.scanner.core.ocr

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.googlecode.tesseract.android.TessBaseAPI
import com.opendoc.scanner.core.model.OcrWordBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class OcrResult(
    val fullText: String,
    val words: List<OcrWordBox>,
    val language: String
)

class OfflineOcrEngine(private val context: Context) {
    private val tessRootDir = File(context.filesDir, "vault/ocr")
    private val tessDataDir = File(tessRootDir, "tessdata")
    private val mutex = Mutex()

    suspend fun ensureBundledModels(): List<String> = withContext(Dispatchers.IO) {
        tessDataDir.mkdirs()
        val bundled = context.assets.list("tessdata").orEmpty()
        bundled.filter { it.endsWith(".traineddata") }.forEach { assetName ->
            val dest = File(tessDataDir, assetName)
            if (!dest.exists() || dest.length() == 0L) {
                context.assets.open("tessdata/$assetName").use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                }
            }
        }
        listInstalledLanguages()
    }

    fun listInstalledLanguages(): List<String> =
        tessDataDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".traineddata") && it.length() > 1024 }
            ?.map { it.name.removeSuffix(".traineddata") }
            ?.sorted()
            .orEmpty()

    suspend fun importTrainedData(uri: Uri, languageCode: String): File = withContext(Dispatchers.IO) {
        tessDataDir.mkdirs()
        val cleanCode = languageCode.lowercase().replace(Regex("[^a-z0-9_-]"), "").ifEmpty { "custom" }
        val dest = File(tessDataDir, "$cleanCode.traineddata")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { output -> input.copyTo(output) }
        } ?: error("Unable to open traineddata file.")
        dest
    }

    suspend fun recognizeBitmap(
        bitmap: Bitmap,
        languages: String = "eng+ind"
    ): OcrResult = mutex.withLock {
        withContext(Dispatchers.Default) {
            ensureBundledModels()
            val installed = listInstalledLanguages().toSet()
            val requested = languages.split("+").filter { it in installed }
            val effectiveLang = if (requested.isNotEmpty()) {
                requested.joinToString("+")
            } else {
                installed.firstOrNull() ?: error("No offline OCR language packs installed.")
            }

            val tess = TessBaseAPI()
            try {
                val ok = tess.init(tessRootDir.absolutePath, effectiveLang)
                check(ok) { "Tesseract failed to initialize language '$effectiveLang'." }
                tess.setImage(bitmap)
                val fullText = tess.utF8Text.orEmpty().trim()
                val words = mutableListOf<OcrWordBox>()
                val w = bitmap.width.coerceAtLeast(1).toFloat()
                val h = bitmap.height.coerceAtLeast(1).toFloat()

                val iterator = tess.resultIterator
                if (iterator != null) {
                    iterator.begin()
                    do {
                        val word = iterator.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD).orEmpty().trim()
                        val box = iterator.getBoundingBox(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                        val conf = iterator.confidence(TessBaseAPI.PageIteratorLevel.RIL_WORD) / 100f
                        if (word.isNotEmpty() && box != null && box.size >= 4) {
                            words.add(
                                OcrWordBox(
                                    text = word,
                                    left = (box[0] / w).coerceIn(0f, 1f),
                                    top = (box[1] / h).coerceIn(0f, 1f),
                                    right = (box[2] / w).coerceIn(0f, 1f),
                                    bottom = (box[3] / h).coerceIn(0f, 1f),
                                    confidence = conf
                                )
                            )
                        }
                    } while (iterator.next(TessBaseAPI.PageIteratorLevel.RIL_WORD))
                    iterator.delete()
                }
                OcrResult(fullText = fullText, words = words, language = effectiveLang)
            } finally {
                tess.recycle()
            }
        }
    }

    suspend fun recognizeTableCells(
        bitmap: Bitmap,
        rowSplits: List<Float>,
        colSplits: List<Float>,
        languages: String = "eng+ind"
    ): List<List<String>> {
        if (rowSplits.size < 2 || colSplits.size < 2) {
            val fallback = recognizeBitmap(bitmap, languages).fullText
            return fallback.lines().filter { it.isNotBlank() }.map { it.split(Regex("\\s{2,}|\\t")) }
        }
        val rows = mutableListOf<List<String>>()
        for (r in 0 until rowSplits.size - 1) {
            val y0 = (rowSplits[r] * bitmap.height).toInt().coerceIn(0, bitmap.height - 2)
            val y1 = (rowSplits[r + 1] * bitmap.height).toInt().coerceIn(y0 + 1, bitmap.height)
            val cellTexts = mutableListOf<String>()
            for (c in 0 until colSplits.size - 1) {
                val x0 = (colSplits[c] * bitmap.width).toInt().coerceIn(0, bitmap.width - 2)
                val x1 = (colSplits[c + 1] * bitmap.width).toInt().coerceIn(x0 + 1, bitmap.width)
                val cellBmp = Bitmap.createBitmap(bitmap, x0, y0, x1 - x0, y1 - y0)
                val txt = runCatching { recognizeBitmap(cellBmp, languages).fullText.replace('\n', ' ') }.getOrDefault("")
                cellBmp.recycle()
                cellTexts.add(txt.trim())
            }
            if (cellTexts.any { it.isNotEmpty() }) rows.add(cellTexts)
        }
        return rows
    }
}
