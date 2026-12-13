package com.example.ocr

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.tan

enum class ExtractionEngine {
    GEMINI_NANO,
    ON_DEVICE_OCR,
    MANUAL
}

data class OcrLine(
    val text: String,
    val left: Int = 0,
    val top: Int = 0,
    val right: Int = 0,
    val bottom: Int = 0,
    val angle: Float = 0f
) {
    val centerX: Float
        get() = (left + right) / 2f

    val centerY: Float
        get() = (top + bottom) / 2f

    val width: Int
        get() = (right - left).coerceAtLeast(0)

    val height: Int
        get() = (bottom - top).coerceAtLeast(0)
}

data class ParsedReceiptLineItem(
    val rawText: String,
    val priceCents: Long,
    val inferredFriendlyName: String? = null
)

data class ParsedReceipt(
    val storeName: String,
    val purchaseDateMillis: Long,
    val totalAmountCents: Long,
    val items: List<ParsedReceiptLineItem>,
    val rawOcrText: String,
    val engineUsed: ExtractionEngine = ExtractionEngine.ON_DEVICE_OCR
)

object FriendlyNameInference {
    private val abbreviations = mapOf(
        "org" to "Organic",
        "bnn" to "Bananas",
        "bnns" to "Bananas",
        "whl" to "Whole",
        "mlk" to "Milk",
        "hvy" to "Heavy",
        "whp" to "Whipping",
        "whpg" to "Whipping",
        "crm" to "Cream",
        "chkn" to "Chicken",
        "chk" to "Chicken",
        "brst" to "Breast",
        "thgh" to "Thighs",
        "brd" to "Bread",
        "sourdgh" to "Sourdough",
        "srdgh" to "Sourdough",
        "btr" to "Butter",
        "chse" to "Cheese",
        "chs" to "Cheese",
        "tom" to "Tomatoes",
        "toms" to "Tomatoes",
        "pot" to "Potatoes",
        "pots" to "Potatoes",
        "avo" to "Avocado",
        "avoc" to "Avocado",
        "yog" to "Yogurt",
        "grk" to "Greek",
        "strw" to "Strawberries",
        "blub" to "Blueberries",
        "rasp" to "Raspberries",
        "appl" to "Apples",
        "orng" to "Oranges",
        "lem" to "Lemons",
        "onin" to "Onions",
        "garl" to "Garlic",
        "spn" to "Spinach",
        "lett" to "Lettuce",
        "cuc" to "Cucumber",
        "choc" to "Chocolate",
        "cof" to "Coffee",
        "esp" to "Espresso",
        "oj" to "Orange Juice",
        "jce" to "Juice",
        "wtr" to "Water",
        "spklg" to "Sparkling",
        "ssg" to "Sausage",
        "bcn" to "Bacon",
        "salm" to "Salmon",
        "psta" to "Pasta",
        "spag" to "Spaghetti",
        "olv" to "Olive",
        "veg" to "Vegetable",
        "frz" to "Frozen",
        "frsh" to "Fresh",
        "lrg" to "Large",
        "med" to "Medium",
        "sml" to "Small",
        "pk" to "Pack",
        "pkt" to "Packet",
        "btl" to "Bottle",
        "bg" to "Bag",
        "bx" to "Box",
        "tin" to "Tin",
        "gf" to "Gluten Free",
        "ff" to "Fat Free",
        "sf" to "Sugar Free",
        "lf" to "Low Fat",
        "semi" to "Semi-Skimmed",
        "skmd" to "Skimmed"
    )

    fun infer(rawText: String): String {
        val cleaned = rawText
            // Strip trailing/standalone 4-5 digit PLU or short product codes
            .replace(Regex("""\b\d{4,6}\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleaned.isBlank()) return rawText.trim()

        val tokens = cleaned.split(" ").filter { it.isNotBlank() }
        val expanded = tokens.map { token ->
            val lower = token.lowercase(Locale.US).replace(Regex("[^a-z0-9-]"), "")
            val mapped = abbreviations[lower]
            if (mapped != null) {
                mapped
            } else if (token.all { !it.isLowerCase() } && token.any { it.isLetter() }) {
                token.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
            } else {
                token
            }
        }
        return expanded.joinToString(" ").trim()
    }
}

object ReceiptTextParser {

    // Match prices at end of line, tolerant of OCR reading £ as a spaced prefix like "2 1.99" or "E1.99"
    private val trailingPriceRegex = Regex(
        """^(.*?)\s+[-+]?(?:[$£€]|£\s*|E\s*)?\s*(\d{1,5}[.,]\d{2})\s*(?:[A-Za-z*]{1,2})?\s*$"""
    )

    private val anyPriceRegex = Regex(
        """(?<!\d)([$£€]?\s*\d{1,5}[.,]\d{2})(?!\d)"""
    )

    private val priceOnlyLineRegex = Regex(
        """^[-+]?(?:[$£€]|2\s+)?\s*(\d{1,5}[.,]\d{2})\s*(?:[A-Za-z*]{1,2})?\s*$"""
    )

    private val nonItemKeywords = listOf(
        "subtotal", "sub-total", "sub total",
        "total", "grand total", "amount due", "balance due", "balance",
        "tax", "sales tax", "vat", "gst", "hst",
        "cash", "change", "tend", "tender", "paid",
        "visa", "mastercard", "amex", "discover", "debit", "credit", "card", "eft", "contactless",
        "approved", "auth", "ref #", "trace", "aid ", "terminal",
        "savings", "you saved", "discount", "coupon", "loyalty", "rewards", "points", "clubcard", "nectar",
        "items sold", "item count", "number of items"
    )

    private val skipStoreKeywords = listOf(
        "welcome", "thank you", "thanks", "receipt", "customer copy",
        "merchant copy", "store #", "reg #", "cashier", "tel", "phone", "http", "www.", "vat no", "vat #"
    )

    private val datePatterns: List<Pair<Regex, String>> = listOf(
        Regex("""\b(\d{4}-\d{1,2}-\d{1,2})\b""") to "yyyy-MM-dd",
        Regex("""\b(\d{1,2}/\d{1,2}/\d{4})\b""") to "dd/MM/yyyy",
        Regex("""\b(\d{1,2}-\d{1,2}-\d{4})\b""") to "dd-MM-yyyy",
        Regex("""\b(\d{1,2}/\d{1,2}/\d{2})\b""") to "dd/MM/yy",
        Regex("""\b(\d{1,2}-\d{1,2}-\d{2})\b""") to "dd-MM-yy",
        Regex("""\b([A-Za-z]{3,9}\s+\d{1,2},?\s+\d{4})\b""") to "MMM d yyyy",
        Regex("""\b(\d{1,2}\s+[A-Za-z]{3,9}\s+\d{4})\b""") to "d MMM yyyy"
    )

    fun parse(ocrLines: List<OcrLine>, fallbackDateMillis: Long = System.currentTimeMillis()): ParsedReceipt {
        val mergedRows = clusterIntoRows(ocrLines)
        val rawText = mergedRows.joinToString("\n")

        val storeName = extractStoreName(mergedRows)
        val dateMillis = extractDateMillis(mergedRows) ?: fallbackDateMillis
        val rawItems = extractLineItems(mergedRows)
        val subtotalCents = extractSubtotalCents(mergedRows)
        var totalCents = extractTotalCents(mergedRows)
        val correctedItems = correctPoundAsTwoArtifacts(rawItems, subtotalCents, totalCents)

        // If extracted total itself appears inflated by a leading '2' (e.g. £14.85 read as 214.85)
        // while items/subtotal match ~total - 200.00 or total - 20.00, fix total as well.
        val itemsSum = correctedItems.sumOf { it.priceCents }
        val referenceSum = subtotalCents ?: itemsSum
        if (totalCents != null && referenceSum > 0L) {
            totalCents = correctTotalPoundArtifact(totalCents, referenceSum)
        }

        val finalTotal = totalCents ?: itemsSum

        return ParsedReceipt(
            storeName = storeName,
            purchaseDateMillis = dateMillis,
            totalAmountCents = finalTotal,
            items = correctedItems,
            rawOcrText = rawText,
            engineUsed = ExtractionEngine.ON_DEVICE_OCR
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

        val heights = nonEmpty.mapNotNull { it.height.takeIf { h -> h > 0 } }.sorted()
        val medianHeight = if (heights.isNotEmpty()) heights[heights.size / 2] else 24
        val tolerance = (medianHeight * 0.85f).coerceAtLeast(14f)

        // Estimate dominant receipt tilt angle from wide lines so tilted photos stay aligned across columns
        val angleSamples = nonEmpty
            .filter { it.width > 80 && it.angle != 0f }
            .map { it.angle }
            .ifEmpty { nonEmpty.map { it.angle }.filter { it != 0f } }
            .sorted()
        val medianAngleDeg = if (angleSamples.isNotEmpty()) angleSamples[angleSamples.size / 2] else 0f
        val tanAngle = tan(Math.toRadians(medianAngleDeg.toDouble())).toFloat()

        fun deskewedY(line: OcrLine): Float = line.centerY - line.centerX * tanAngle

        val sorted = nonEmpty.sortedWith(compareBy<OcrLine> { deskewedY(it) }.thenBy { it.left })
        val rows = mutableListOf<MutableList<OcrLine>>()
        val rowAnchorY = mutableListOf<Float>()

        for (line in sorted) {
            val lineY = deskewedY(line)
            var bestRowIdx = -1
            var bestDistance = Float.MAX_VALUE

            for (i in rows.indices) {
                val dist = abs(rowAnchorY[i] - lineY)
                if (dist <= tolerance && dist < bestDistance) {
                    // Only merge into an existing row if it does not horizontally overlap existing spans
                    val overlapsHorizontally = rows[i].any { existing ->
                        val overlap = minOf(existing.right, line.right) - maxOf(existing.left, line.left)
                        val minW = minOf(existing.width, line.width).coerceAtLeast(1)
                        overlap > minW * 0.35f
                    }
                    if (!overlapsHorizontally) {
                        bestDistance = dist
                        bestRowIdx = i
                    }
                }
            }

            if (bestRowIdx >= 0) {
                rows[bestRowIdx].add(line)
                rowAnchorY[bestRowIdx] = rows[bestRowIdx].map { deskewedY(it) }.average().toFloat()
            } else {
                rows.add(mutableListOf(line))
                rowAnchorY.add(lineY)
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
            if (Regex("""^\d+\s+[A-Za-z0-9\s]+(st|street|ave|avenue|rd|road|blvd|dr|drive|ln|lane|way|close)\b""", RegexOption.IGNORE_CASE).containsMatchIn(row)) {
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
            // Handle MM/DD vs DD/MM cleanly: if pattern is dd/MM/yyyy and middle token > 12, swap to MM/dd/yyyy
            val patternsToTry = when (pattern) {
                "dd/MM/yyyy" -> listOf("dd/MM/yyyy", "MM/dd/yyyy")
                "dd-MM-yyyy" -> listOf("dd-MM-yyyy", "MM-dd-yyyy")
                "dd/MM/yy" -> listOf("dd/MM/yy", "MM/dd/yy")
                "dd-MM-yy" -> listOf("dd-MM-yy", "MM-dd-yy")
                else -> listOf(pattern)
            }
            for (fmt in patternsToTry) {
                try {
                    val sdf = SimpleDateFormat(fmt, Locale.US).apply {
                        isLenient = false
                        if (fmt.endsWith("yy") && !fmt.endsWith("yyyy")) {
                            val cal = Calendar.getInstance()
                            cal.set(2000, Calendar.JANUARY, 1)
                            set2DigitYearStart(cal.time)
                        }
                    }
                    val parsed = sdf.parse(rawDate)
                    if (parsed != null) return parsed.time
                } catch (_: Exception) {
                    // Try next format
                }
            }
        }
        return null
    }

    private fun extractSubtotalCents(rows: List<String>): Long? {
        for (i in rows.indices.reversed()) {
            val row = rows[i]
            val lower = row.lowercase(Locale.US)
            if (lower.contains("subtotal") || lower.contains("sub-total") || lower.contains("sub total")) {
                findLastPriceCents(row)?.let { return it }
                if (i + 1 < rows.size && priceOnlyLineRegex.matches(rows[i + 1])) {
                    findLastPriceCents(rows[i + 1])?.let { return it }
                }
            }
        }
        return null
    }

    private fun extractTotalCents(rows: List<String>): Long? {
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

            // Handle cases where ML Kit separated '£' as '2 ' before the real price: e.g., "ORG MILK 2 1.50"
            val spacedPoundArtifact = Regex("""^(.*?)\s+2\s+(\d{1,3}[.,]\d{2})\s*(?:[A-Za-z*]{1,2})?\s*$""")
            val spacedMatch = spacedPoundArtifact.find(row)
            val (rawDescCandidate, priceToken) = if (spacedMatch != null) {
                spacedMatch.groupValues[1] to spacedMatch.groupValues[2]
            } else {
                val match = trailingPriceRegex.find(row) ?: continue
                match.groupValues[1] to match.groupValues[2]
            }

            val rawDescription = cleanDescription(rawDescCandidate)
            val priceCents = parseMoneyCents(priceToken) ?: continue

            if (priceCents <= 0L || priceCents > 500_000L) continue
            if (Regex("""\s-\s*[$£€]?\d+[.,]\d{2}""").containsMatchIn(row)) {
                continue
            }
            if (rawDescription.length < 2) continue
            if (rawDescription.none { it.isLetter() }) continue

            items.add(
                ParsedReceiptLineItem(
                    rawText = rawDescription,
                    priceCents = priceCents,
                    inferredFriendlyName = FriendlyNameInference.infer(rawDescription)
                )
            )
        }
        return items
    }

    /**
     * Detects and fixes cases where OCR misread a currency symbol like '£' as a leading '2'
     * (e.g. £1.99 -> 21.99, £4.50 -> 24.50, £12.00 -> 212.00), using the receipt subtotal or total as ground truth.
     */
    private fun correctPoundAsTwoArtifacts(
        items: List<ParsedReceiptLineItem>,
        subtotalCents: Long?,
        totalCents: Long?
    ): List<ParsedReceiptLineItem> {
        if (items.isEmpty()) return items
        val referenceTotal = subtotalCents ?: totalCents ?: return items
        if (referenceTotal <= 0L) return items

        var currentItems = items.toMutableList()
        var currentSum = currentItems.sumOf { it.priceCents }

        // Only adjust if the parsed items sum significantly exceeds the reference total
        if (currentSum <= referenceTotal + 50L) return currentItems

        // Candidates: prices starting with '2' where stripping the leading '2' subtracts 20.00 (2000c) or 200.00 (20000c)
        val candidates = currentItems.indices.mapNotNull { idx ->
            val cents = currentItems[idx].priceCents
            val delta = leadingTwoReductionCents(cents)
            if (delta != null && currentSum - delta >= 0L) idx to delta else null
        }.sortedByDescending { it.second }

        for ((idx, delta) in candidates) {
            val newSum = currentSum - delta
            if (abs(newSum - referenceTotal) < abs(currentSum - referenceTotal) &&
                newSum >= (referenceTotal * 0.75).toLong()
            ) {
                val item = currentItems[idx]
                currentItems[idx] = item.copy(priceCents = item.priceCents - delta)
                currentSum = newSum
            }
            if (currentSum <= referenceTotal + 50L) break
        }
        return currentItems
    }

    private fun leadingTwoReductionCents(cents: Long): Long? {
        return when {
            cents in 2001L..2999L -> 2000L // 2X.XX -> X.XX
            cents in 20001L..29999L -> 20000L // 2XX.XX -> XX.XX
            else -> null
        }
    }

    private fun correctTotalPoundArtifact(totalCents: Long, referenceSum: Long): Long {
        val delta = leadingTwoReductionCents(totalCents) ?: return totalCents
        val corrected = totalCents - delta
        return if (abs(corrected - referenceSum) < abs(totalCents - referenceSum)) {
            corrected
        } else {
            totalCents
        }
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
