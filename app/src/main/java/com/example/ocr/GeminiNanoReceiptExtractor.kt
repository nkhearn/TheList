package com.example.ocr

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.example.data.util.Formatters
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.ImagePart
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.math.RoundingMode

@Serializable
internal data class NanoReceiptJson(
    val storeName: String = "",
    val date: String = "",
    val total: Double = 0.0,
    val items: List<NanoReceiptItemJson> = emptyList()
)

@Serializable
internal data class NanoReceiptItemJson(
    val rawText: String = "",
    val friendlyName: String = "",
    val price: Double = 0.0
)

enum class NanoAvailability {
    AVAILABLE,
    DOWNLOADABLE,
    DOWNLOADING,
    UNAVAILABLE
}

class GeminiNanoReceiptExtractor(
    private val context: Context,
    private val ocrFallback: MlKitReceiptScanner = MlKitReceiptScanner(context)
) {
    private val generativeModel: GenerativeModel by lazy {
        Generation.getClient()
    }

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun checkAvailability(): NanoAvailability = withContext(Dispatchers.IO) {
        try {
            when (generativeModel.checkStatus()) {
                FeatureStatus.AVAILABLE -> NanoAvailability.AVAILABLE
                FeatureStatus.DOWNLOADABLE -> NanoAvailability.DOWNLOADABLE
                FeatureStatus.DOWNLOADING -> NanoAvailability.DOWNLOADING
                else -> NanoAvailability.UNAVAILABLE
            }
        } catch (_: Throwable) {
            NanoAvailability.UNAVAILABLE
        }
    }

    fun downloadModel(): Flow<DownloadStatus> = generativeModel.download()

    suspend fun scanReceiptUri(uri: Uri): ParsedReceipt = withContext(Dispatchers.IO) {
        val bitmap = ReceiptBitmapLoader.loadOrientedBitmap(context, uri)
        val availability = checkAvailability()
        if (availability == NanoAvailability.AVAILABLE) {
            val nanoParsed = runCatching { extractWithNano(bitmap) }.getOrNull()
            if (nanoParsed != null && nanoParsed.items.isNotEmpty()) {
                return@withContext nanoParsed
            }
        }
        ocrFallback.scanReceiptBitmap(bitmap)
    }

    internal suspend fun extractWithNano(bitmap: Bitmap): ParsedReceipt? {
        val prompt = """
            ## Task
            Extract receipt details from the photo into valid JSON only.
            ## Rules
            - Read currency symbols carefully: do NOT confuse £ with the digit 2.
            - Align each product line with its exact price on the right.
            - Ignore subtotal, tax, change, card, and loyalty rows in items.
            - For each item, include "rawText" (exact receipt text) and "friendlyName" (clear human-readable product name).
            - Use YYYY-MM-DD for "date" if visible, otherwise empty string.
            ## Output Schema
            {"storeName":"...","date":"YYYY-MM-DD","total":0.00,"items":[{"rawText":"...","friendlyName":"...","price":0.00}]}
        """.trimIndent()

        val request = generateContentRequest(
            ImagePart(bitmap),
            TextPart(prompt)
        ) {
            temperature = 0.1f
            maxOutputTokens = 1024
        }

        val response = generativeModel.generateContent(request)
        val rawResponse = response.candidates.firstOrNull()?.text ?: return null
        return parseNanoJson(rawResponse)
    }

    internal fun parseNanoJson(
        rawResponse: String,
        fallbackDateMillis: Long = System.currentTimeMillis()
    ): ParsedReceipt? {
        val cleaned = rawResponse
            .replace("```json", "", ignoreCase = true)
            .replace("```", "")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val jsonSlice = cleaned.substring(start, end + 1)

        val decoded = runCatching {
            jsonParser.decodeFromString<NanoReceiptJson>(jsonSlice)
        }.getOrNull() ?: return null

        val parsedItems = decoded.items.mapNotNull { item ->
            val raw = item.rawText.trim().ifBlank { item.friendlyName.trim() }
            if (raw.isBlank()) return@mapNotNull null
            val cents = toCents(item.price)
            if (cents <= 0L) return@mapNotNull null
            val friendly = item.friendlyName.trim()
                .takeIf { it.isNotBlank() }
                ?: FriendlyNameInference.infer(raw)
            ParsedReceiptLineItem(
                rawText = raw,
                priceCents = cents,
                inferredFriendlyName = friendly
            )
        }

        val totalCents = toCents(decoded.total).takeIf { it > 0L }
            ?: parsedItems.sumOf { it.priceCents }

        val dateMillis = decoded.date.trim()
            .takeIf { it.isNotEmpty() }
            ?.let { Formatters.parseDateInput(it) }
            ?: fallbackDateMillis

        return ParsedReceipt(
            storeName = decoded.storeName.trim().ifBlank { "Scanned Store" },
            purchaseDateMillis = dateMillis,
            totalAmountCents = totalCents,
            items = parsedItems,
            rawOcrText = rawResponse,
            engineUsed = ExtractionEngine.GEMINI_NANO
        )
    }

    private fun toCents(amount: Double): Long {
        if (amount.isNaN() || amount.isInfinite() || amount < 0.0) return 0L
        return BigDecimal.valueOf(amount)
            .multiply(BigDecimal(100))
            .setScale(0, RoundingMode.HALF_UP)
            .toLong()
    }

    fun close() {
        runCatching { generativeModel.close() }
    }
}
