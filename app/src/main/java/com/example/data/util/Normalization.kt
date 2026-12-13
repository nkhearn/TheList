package com.example.data.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Currency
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
    fun currencySymbol(locale: Locale = Locale.getDefault()): String {
        return runCatching {
            val currency = Currency.getInstance(locale)
            currency.getSymbol(locale)
        }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: runCatching {
                NumberFormat.getCurrencyInstance(locale).currency?.getSymbol(locale)
            }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: "$"
    }

    fun formatCents(cents: Long, locale: Locale = Locale.getDefault()): String {
        val formatter = NumberFormat.getCurrencyInstance(locale)
        return formatter.format(cents / 100.0)
    }

    fun formatDecimalCents(cents: Long): String {
        return String.format(Locale.US, "%.2f", cents / 100.0)
    }

    fun parsePriceToCents(input: String, locale: Locale = Locale.getDefault()): Long? {
        val symbol = currencySymbol(locale)
        var cleaned = input.trim()
            .replace(symbol, "")
            .replace("$", "")
            .replace("£", "")
            .replace("€", "")
            .replace("¥", "")
            .replace(Regex("\\s+"), "")
            .trim()

        if (cleaned.isEmpty()) return null

        // Handle comma as decimal separator when no period is present (e.g. "4,50")
        cleaned = if (!cleaned.contains('.') && Regex("""^\d+,\d{1,2}$""").matches(cleaned)) {
            cleaned.replace(',', '.')
        } else {
            cleaned.replace(",", "")
        }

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
        val formats = listOf("yyyy-MM-dd", "dd/MM/yyyy", "MM/dd/yyyy", "MMM d, yyyy")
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
