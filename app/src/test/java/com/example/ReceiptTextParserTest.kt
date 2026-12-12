package com.example

import com.example.ocr.OcrLine
import com.example.ocr.ReceiptTextParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ReceiptTextParserTest {

    @Test
    fun `parses two-column bounding-box receipt accurately`() {
        val lines = listOf(
            OcrLine("FRESH MARKET GROCERY", left = 40, top = 20, right = 420, bottom = 55),
            OcrLine("123 OAK STREET", left = 80, top = 62, right = 360, bottom = 88),
            OcrLine("12/05/2026 14:32", left = 40, top = 96, right = 260, bottom = 122),
            // Left column items and right column prices at matching Y coordinates
            OcrLine("ORG BNN 4011", left = 40, top = 160, right = 240, bottom = 186),
            OcrLine("2.49 F", left = 360, top = 162, right = 440, bottom = 188),
            OcrLine("HVY WHP CRM 16OZ", left = 40, top = 200, right = 280, bottom = 226),
            OcrLine("$4.79 T", left = 360, top = 198, right = 445, bottom = 224),
            OcrLine("SUBTOTAL", left = 40, top = 260, right = 180, bottom = 286),
            OcrLine("7.28", left = 370, top = 260, right = 440, bottom = 286),
            OcrLine("TAX", left = 40, top = 296, right = 110, bottom = 322),
            OcrLine("0.38", left = 370, top = 296, right = 440, bottom = 322),
            OcrLine("TOTAL", left = 40, top = 336, right = 140, bottom = 366),
            OcrLine("$7.66", left = 355, top = 335, right = 445, bottom = 365),
            OcrLine("VISA 4242", left = 40, top = 380, right = 180, bottom = 406),
            OcrLine("7.66", left = 370, top = 380, right = 440, bottom = 406)
        )

        val parsed = ReceiptTextParser.parse(lines, fallbackDateMillis = 0L)

        assertEquals("FRESH MARKET GROCERY", parsed.storeName)
        assertEquals(766L, parsed.totalAmountCents)
        assertEquals(2, parsed.items.size)
        assertEquals("ORG BNN 4011", parsed.items[0].rawText)
        assertEquals(249L, parsed.items[0].priceCents)
        assertEquals("HVY WHP CRM 16OZ", parsed.items[1].rawText)
        assertEquals(479L, parsed.items[1].priceCents)

        val cal = Calendar.getInstance().apply { timeInMillis = parsed.purchaseDateMillis }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
        assertEquals(5, cal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun `falls back to sum of items when total line is missing`() {
        val raw = """
            CORNER DELI
            2026-11-10
            SOURDOUGH LOAF 5.50
            AVOCADO HASS 1.99
        """.trimIndent()

        val parsed = ReceiptTextParser.parsePlainText(raw, fallbackDateMillis = 0L)
        assertEquals("CORNER DELI", parsed.storeName)
        assertEquals(2, parsed.items.size)
        assertEquals(749L, parsed.totalAmountCents)
        assertTrue(parsed.purchaseDateMillis > 0L)
    }
}
