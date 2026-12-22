package com.opendoc.scanner.core.ocr

data class ReceiptLineItem(
    val description: String,
    val amount: String
)

data class ParsedReceipt(
    val merchant: String,
    val date: String,
    val total: String,
    val items: List<ReceiptLineItem>,
    val rawText: String
) {
    fun toTableRows(): List<List<String>> = buildList {
        add(listOf("Merchant", merchant))
        add(listOf("Date", date))
        add(listOf("Item Description", "Amount"))
        items.forEach { add(listOf(it.description, it.amount)) }
        add(listOf("TOTAL", total))
    }
}

enum class TranslationDirection(val label: String) {
    EN_TO_ID("English -> Indonesian"),
    ID_TO_EN("Indonesian -> English")
}

object StructuredDocumentParsers {

    private val dateRegex = Regex("""\b(\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|\d{4}[/-]\d{1,2}[/-]\d{1,2})\b""")
    private val priceLineRegex = Regex("""^(.+?)\s+(?:Rp\.?|IDR|\$|USD|EUR)?\s*([0-9]{1,3}(?:[.,][0-9]{3})*(?:[.,][0-9]{2})?|[0-9]+[.,][0-9]{2})$""")
    private val totalRegex = Regex("""(?i)(total|grand\s*total|jumlah|bayar|amount\s*due|subtotal)[^\d]*([0-9][0-9.,]*)""")

    fun parseReceipt(ocrText: String): ParsedReceipt {
        val lines = ocrText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val merchant = lines.firstOrNull { it.length >= 3 && !it.all { ch -> ch.isDigit() || ch == '-' } }
            ?: "Unknown Merchant"
        val date = lines.firstNotNullOfOrNull { dateRegex.find(it)?.value } ?: "Not detected"
        var total = "0"
        val items = mutableListOf<ReceiptLineItem>()

        lines.forEach { line ->
            val totMatch = totalRegex.find(line)
            if (totMatch != null) {
                total = totMatch.groupValues[2]
            } else {
                val m = priceLineRegex.find(line)
                if (m != null) {
                    val desc = m.groupValues[1].trim()
                    val amt = m.groupValues[2].trim()
                    if (desc.length >= 2 && !desc.contains("change", ignoreCase = true) && !desc.contains("kembali", ignoreCase = true)) {
                        items.add(ReceiptLineItem(desc, amt))
                    }
                }
            }
        }
        return ParsedReceipt(
            merchant = merchant,
            date = date,
            total = total,
            items = items,
            rawText = ocrText
        )
    }

    fun normalizeFormulaToLatex(ocrText: String): String {
        var latex = ocrText.trim()
        val replacements = listOf(
            "×" to "\\times ",
            "÷" to "\\div ",
            "±" to "\\pm ",
            "≤" to "\\le ",
            "≥" to "\\ge ",
            "≠" to "\\neq ",
            "≈" to "\\approx ",
            "∞" to "\\infty ",
            "π" to "\\pi ",
            "θ" to "\\theta ",
            "α" to "\\alpha ",
            "β" to "\\beta ",
            "∑" to "\\sum ",
            "∫" to "\\int ",
            "√" to "\\sqrt",
            "²" to "^2",
            "³" to "^3",
            "->" to "\\rightarrow ",
            "<=" to "\\le ",
            ">=" to "\\ge "
        )
        replacements.forEach { (from, to) -> latex = latex.replace(from, to) }
        latex = Regex("""\bsqrt\s*\(([^)]+)\)""").replace(latex, """\\sqrt{$1}""")
        latex = Regex("""([A-Za-z0-9]+)\s*/\s*([A-Za-z0-9]+)""").replace(latex, """\\frac{$1}{$2}""")
        return latex
    }

    private val enToIdBase: Map<String, String> = mapOf(
        "document" to "dokumen",
        "documents" to "dokumen",
        "invoice" to "faktur",
        "receipt" to "struk",
        "contract" to "kontrak",
        "agreement" to "perjanjian",
        "signature" to "tanda tangan",
        "date" to "tanggal",
        "total" to "jumlah total",
        "subtotal" to "subtotal",
        "tax" to "pajak",
        "discount" to "diskon",
        "amount" to "jumlah",
        "price" to "harga",
        "quantity" to "kuantitas",
        "description" to "deskripsi",
        "name" to "nama",
        "address" to "alamat",
        "phone" to "telepon",
        "email" to "surel",
        "company" to "perusahaan",
        "customer" to "pelanggan",
        "client" to "klien",
        "payment" to "pembayaran",
        "paid" to "lunas",
        "approved" to "disetujui",
        "confidential" to "rahasia",
        "verified" to "terverifikasi",
        "page" to "halaman",
        "chapter" to "bab",
        "section" to "bagian",
        "summary" to "ringkasan",
        "report" to "laporan",
        "certificate" to "sertifikat",
        "identity" to "identitas",
        "card" to "kartu",
        "passport" to "paspor",
        "license" to "lisensi",
        "number" to "nomor",
        "valid" to "berlaku",
        "expired" to "kedaluwarsa",
        "note" to "catatan",
        "notes" to "catatan",
        "please" to "mohon",
        "thank" to "terima kasih",
        "thanks" to "terima kasih",
        "office" to "kantor",
        "school" to "sekolah",
        "university" to "universitas",
        "student" to "mahasiswa",
        "exam" to "ujian",
        "question" to "pertanyaan",
        "answer" to "jawaban",
        "table" to "tabel",
        "file" to "berkas",
        "folder" to "folder",
        "copy" to "salinan",
        "original" to "asli",
        "month" to "bulan",
        "year" to "tahun",
        "day" to "hari",
        "from" to "dari",
        "to" to "kepada",
        "with" to "dengan",
        "without" to "tanpa",
        "and" to "dan",
        "or" to "atau",
        "for" to "untuk",
        "of" to "dari",
        "in" to "di",
        "on" to "pada",
        "the" to "",
        "is" to "adalah",
        "are" to "adalah",
        "this" to "ini",
        "that" to "itu",
        "here" to "di sini",
        "all" to "semua",
        "new" to "baru",
        "important" to "penting",
        "required" to "wajib",
        "optional" to "opsional",
        "terms" to "ketentuan",
        "conditions" to "syarat",
        "privacy" to "privasi",
        "policy" to "kebijakan",
        "account" to "akun",
        "bank" to "bank",
        "transfer" to "transfer",
        "cash" to "tunai",
        "balance" to "saldo",
        "due" to "jatuh tempo",
        "issued" to "diterbitkan",
        "signed" to "ditandatangani"
    )

    private val idToEnBase: Map<String, String> = enToIdBase.entries
        .filter { it.value.isNotBlank() }
        .associate { (k, v) -> v to k }

    fun translateOffline(
        sourceText: String,
        direction: TranslationDirection,
        customGlossary: Map<String, String> = emptyMap()
    ): String {
        val dict = buildMap {
            putAll(if (direction == TranslationDirection.EN_TO_ID) enToIdBase else idToEnBase)
            customGlossary.forEach { (k, v) -> put(k.lowercase().trim(), v.trim()) }
        }
        return sourceText.lines().joinToString("\n") { line ->
            if (line.isBlank()) return@joinToString ""
            val tokens = Regex("""([A-Za-z]+|[^A-Za-z]+)""").findAll(line).map { it.value }.toList()
            tokens.joinToString("") { token ->
                if (!token.first().isLetter()) {
                    token
                } else {
                    val lower = token.lowercase()
                    val mapped = dict[lower]
                    when {
                        mapped == null -> token
                        mapped.isEmpty() -> ""
                        token.first().isUpperCase() -> mapped.replaceFirstChar { it.uppercase() }
                        else -> mapped
                    }
                }
            }.replace(Regex(" {2,}"), " ").trim()
        }
    }

    fun parseCustomGlossaryTsv(content: String): Map<String, String> = buildMap {
        content.lines().forEach { line ->
            val parts = line.split('\t', '=', ',')
            if (parts.size >= 2) {
                val src = parts[0].trim()
                val dst = parts[1].trim()
                if (src.isNotEmpty() && dst.isNotEmpty()) put(src.lowercase(), dst)
            }
        }
    }
}
