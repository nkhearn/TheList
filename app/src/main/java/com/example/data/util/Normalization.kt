package com.example.data.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Normalization {
    fun normalizeStoreName(storeName: String): String {
        return storeName
            .trim()
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
    }

    fun normalizeRawItemText(rawText: String): String {
        return rawText
            .trim()
            .lowercase(Locale.US)
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun normalizeProductKey(friendlyName: String): String {
        return friendlyName
            .trim()
            .lowercase(Locale.US)
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

object Formatters {
    fun formatCents(cents: Long): String {
        val formatter = NumberFormat.getCurrencyInstance(Locale.getDefault())
        return formatter.format(cents / 100.0)
    }

    fun formatDecimalCents(cents: Long): String {
        return String.format(Locale.US, "%.2f", cents / 100.0)
    }

    fun parsePriceToCents(input: String): Long? {
        val cleaned = input.trim()
            .replace("$", "")
            .replace("£", "")
            .replace("€", "")
            .replace(",", "")
            .trim()
        if (cleaned.isEmpty()) return null
        return try {
            val decimal = BigDecimal(cleaned)
            if (decimal < BigDecimal.ZERO) return null
            decimal.multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun formatDate(millis: Long): String {
        val sdf = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    fun formatDateInput(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date(millis))
    }

    fun parseDateInput(input: String): Long? {
        val trimmed = input.trim()
        val formats = listOf("yyyy-MM-dd", "MM/dd/yyyy", "dd/MM/yyyy", "MMM d, yyyy")
        for (pattern in formats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                val date = sdf.parse(trimmed)
                if (date != null) return date.time
            } catch (_: Exception) {
                // Try next format
            }
        }
        return null
    }
}
