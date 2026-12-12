package com.example.ocr

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

data class OcrLine(
    val text: String,
    val left: Int = 0,
    val top: Int = 0,
    val right: Int = 0,
    val bottom: Int = 0
) {
    val centerY: Float
        get() = (top + bottom) / 2f

    val height: Int
        get() = (bottom - top).coerceAtLeast(0)
}

data class ParsedReceiptLineItem(
    val rawText: String,
    val priceCents: Long
)

data class ParsedReceipt(
    val storeName: String,
    val purchaseDateMillis: Long,
    val totalAmountCents: Long,
    val items: List<ParsedReceiptLineItem>,
    val rawOcrText: String
)

object ReceiptTextParser {

    private val trailingPriceRegex = Regex(
        """^(.*?)\s+[-+]?[$£€]?\s*(\d{1,5}[.,]\d{2})\s*(?:[A-Za-z*]{1,2})?\s*$"""
    )

    private val anyPriceRegex = Regex(
        """(?<!\d)([$£€]?\s*\d{1,5}[.,]\d{2})(?!\d)"""
    )

    private val nonItemKeywords = listOf(
        "subtotal", "sub-total", "sub total",
        "total", "grand total", "amount due", "balance due", "balance",
        "tax", "sales tax", "vat", "gst", "hst",
        "cash", "change", "tend", "tender", "paid",
        "visa", "mastercard", "amex", "discover", "debit", "credit", "card", "eft",
        "approved", "auth", "ref #", "trace", "aid ", "terminal",
        "savings", "you saved", "discount", "coupon", "loyalty", "rewards", "points",
        "items sold", "item count", "number of items"
    )

    private val skipStoreKeywords = listOf(
        "welcome", "thank you", "thanks", "receipt", "customer copy",
        "merchant copy", "store #", "reg #", "cashier", "tel", "phone", "http", "www."
    )

    private val datePatterns: List<Pair<Regex, String>> = listOf(
        Regex("""\b(\d{4}-\d{1,2}-\d{1,2})\b""") to "yyyy-MM-dd",
        Regex("""\b(\d{1,2}/\d{1,2}/\d{4})\b""") to "MM/dd/yyyy",
        Regex("""\b(\d{1,2}-\d{1,2}-\d{4})\b""") to "MM-dd-yyyy",
        Regex("""\b(\d{1,2}/\d{1,2}/\d{2})\b""") to "MM/dd/yy",
        Regex("""\b(\d{1,2}-\d{1,2}-\d{2})\b""") to "MM-dd-yy",
        Regex("""\b([A-Za-z]{3,9}\s+\d{1,2},?\s+\d{4})\b""") to "MMM d yyyy",
        Regex("""\b(\d{1,2}\s+[A-Za-z]{3,9}\s+\d{4})\b""") to "d MMM yyyy"
    )

    fun parse(ocrLines: List<OcrLine>, fallbackDateMillis: Long = System.currentTimeMillis()): ParsedReceipt {
        val mergedRows = clusterIntoRows(ocrLines)
        val rawText = mergedRows.joinToString("\n")

        val storeName = extractStoreName(mergedRows)
        val dateMillis = extractDateMillis(mergedRows) ?: fallbackDateMillis
        val items = extractLineItems(mergedRows)
        val totalCents = extractTotalCents(mergedRows)
            ?: items.sumOf { it.priceCents }

        return ParsedReceipt(
            storeName = storeName,
            purchaseDateMillis = dateMillis,
            totalAmountCents = totalCents,
            items = items,
            rawOcrText = rawText
        )
    }

    fun parsePlainText(rawText: String, fallbackDateMillis: Long = System.currentTimeMillis()): ParsedReceipt {
        val lines = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { OcrLine(text = it) }
        return parse(lines, fallbackDateMillis)
    }

    internal fun clusterIntoRows(lines: List<OcrLine>): List<String> {
        val nonEmpty = lines.filter { it.text.isNotBlank() }
        if (nonEmpty.isEmpty()) return emptyList()

        val hasCoordinates = nonEmpty.any { it.bottom > it.top }
        if (!hasCoordinates) {
            return nonEmpty.map { it.text.trim() }
        }

        val heights = nonEmpty.mapNotNull { line ->
            line.height.takeIf { it > 0 }
        }.sorted()
        val medianHeight = if (heights.isNotEmpty()) heights[heights.size / 2] else 24
        val tolerance = (medianHeight * 0.55f).coerceAtLeast(10f)

        val sortedByY = nonEmpty.sortedBy { it.centerY }
        val rows = mutableListOf<MutableList<OcrLine>>()
        val rowAnchorY = mutableListOf<Float>()

        for (line in sortedByY) {
            val idx = rowAnchorY.indexOfFirst { anchor -> abs(anchor - line.centerY) <= tolerance }
            if (idx >= 0) {
                rows[idx].add(line)
                rowAnchorY[idx] = rows[idx].map { it.centerY }.average().toFloat()
            } else {
                rows.add(mutableListOf(line))
                rowAnchorY.add(line.centerY)
            }
        }

        return rows.map { row ->
            row.sortedBy { it.left }
                .joinToString(" ") { it.text.trim() }
                .replace(Regex("\\s+"), " ")
                .trim()
        }.filter { it.isNotEmpty() }
    }

    private fun extractStoreName(rows: List<String>): String {
        val candidates = rows.take(6)
        for (row in candidates) {
            val lower = row.lowercase(Locale.US)
            if (row.length < 2) continue
            if (anyPriceRegex.containsMatchIn(row)) continue
            if (extractDateFromRow(row) != null) continue
            if (skipStoreKeywords.any { lower.contains(it) }) continue
            if (row.count { it.isDigit() } > row.count { it.isLetter() }) continue
            // Skip street addresses like "123 MAIN ST"
            if (Regex("""^\d+\s+[A-Za-z0-9\s]+(st|street|ave|avenue|rd|road|blvd|dr|drive|ln|lane)\b""", RegexOption.IGNORE_CASE).containsMatchIn(row)) {
                continue
            }
            return row.take(48).trim()
        }
        return "Scanned Store"
    }

    private fun extractDateMillis(rows: List<String>): Long? {
        for (row in rows) {
            val parsed = extractDateFromRow(row)
            if (parsed != null) return parsed
        }
        return null
    }

    private fun extractDateFromRow(row: String): Long? {
        for ((regex, pattern) in datePatterns) {
            val match = regex.find(row) ?: continue
            val rawDate = match.groupValues[1].replace(",", "").replace(Regex("\\s+"), " ")
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    if (pattern.endsWith("yy") && !pattern.endsWith("yyyy")) {
                        val cal = Calendar.getInstance()
                        cal.set(2000, Calendar.JANUARY, 1)
                        set2DigitYearStart(cal.time)
                    }
                }
                val parsed = sdf.parse(rawDate)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Continue trying other formats
            }
        }
        return null
    }

    private fun extractTotalCents(rows: List<String>): Long? {
        // Scan bottom-up for explicit GRAND TOTAL / TOTAL / AMOUNT DUE / BALANCE DUE
        val totalTriggers = listOf(
            Regex("""\bgrand\s+total\b""", RegexOption.IGNORE_CASE),
            Regex("""(?<!sub)(?<!sub-)(?<!sub\s)\btotal\b""", RegexOption.IGNORE_CASE),
            Regex("""\bamount\s+due\b""", RegexOption.IGNORE_CASE),
            Regex("""\bbalance\s+due\b""", RegexOption.IGNORE_CASE)
        )
        for (trigger in totalTriggers) {
            for (i in rows.indices.reversed()) {
                val row = rows[i]
                val lower = row.lowercase(Locale.US)
                if (lower.contains("subtotal") || lower.contains("sub-total") || lower.contains("sub total")) continue
                if (lower.contains("tax total") || lower.contains("total savings") || lower.contains("total items")) continue
                if (!trigger.containsMatchIn(row)) continue

                val priceInRow = findLastPriceCents(row)
                if (priceInRow != null) return priceInRow

                // Sometimes the total number sits on the next line
                if (i + 1 < rows.size) {
                    val nextLinePrice = findLastPriceCents(rows[i + 1])
                    if (nextLinePrice != null) return nextLinePrice
                }
            }
        }
        return null
    }

    private fun extractLineItems(rows: List<String>): List<ParsedReceiptLineItem> {
        val items = mutableListOf<ParsedReceiptLineItem>()
        for (row in rows) {
            val lower = row.lowercase(Locale.US)
            if (isNonItemRow(lower)) continue

            val match = trailingPriceRegex.find(row) ?: continue
            val rawDescription = cleanDescription(match.groupValues[1])
            val priceToken = match.groupValues[2]
            val priceCents = parseMoneyCents(priceToken) ?: continue

            // Ignore negative discounts or zero/unreasonably huge numbers unless valid
            if (priceCents <= 0L || priceCents > 500_000L) continue
            if (row.contains("-$") || row.contains("-$priceToken") || Regex("""\s-\d+[.,]\d{2}""").containsMatchIn(row)) {
                continue
            }
            if (rawDescription.length < 2) continue
            if (rawDescription.none { it.isLetter() }) continue

            items.add(
                ParsedReceiptLineItem(
                    rawText = rawDescription,
                    priceCents = priceCents
                )
            )
        }
        return items
    }

    private fun isNonItemRow(lowerRow: String): Boolean {
        return nonItemKeywords.any { keyword ->
            Regex("""\b${Regex.escape(keyword.trim())}\b""").containsMatchIn(lowerRow) ||
                lowerRow.startsWith(keyword)
        }
    }

    private fun cleanDescription(raw: String): String {
        return raw
            .replace(Regex("""^\d+\s*[xX@]\s*"""), "")
            .replace(Regex("""\s*[@]\s*\d+[.,]\d{2}.*$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun findLastPriceCents(text: String): Long? {
        val matches = anyPriceRegex.findAll(text).toList()
        if (matches.isEmpty()) return null
        val token = matches.last().groupValues[1]
        return parseMoneyCents(token)
    }

    private fun parseMoneyCents(raw: String): Long? {
        val normalized = raw
            .replace("$", "")
            .replace("£", "")
            .replace("€", "")
            .replace(",", ".")
            .replace(Regex("\\s+"), "")
            .trim()
        return try {
            BigDecimal(normalized)
                .multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: Exception) {
            null
        }
    }
}
