package com.rex.transactions.capture

import com.rex.transactions.automation.models.ExtractedData
import com.rex.transactions.automation.models.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class TransactionMapperTest {

    private fun dateOf(raw: String): String {
        val extracted = ExtractedData(
            amount = "1000",
            recipient = "Test",
            date = raw,
            reference = "REF123",
            type = TransactionType.SENT
        )
        return TransactionMapper.mapToEntity(extracted, "WAVE").date
    }

    @Test
    fun `parses Wave french date with abbreviated month and PM`() {
        // "25 févr. 2026 4:24 PM" -> 2026-02-25T16:24:00
        assertEquals("2026-02-25T16:24:00", dateOf("25 févr. 2026 4:24 PM"))
    }

    @Test
    fun `parses Wave french date with full month name and PM`() {
        // "6 mars 2026 8:00 PM" -> 2026-03-06T20:00:00
        assertEquals("2026-03-06T20:00:00", dateOf("6 mars 2026 8:00 PM"))
    }

    @Test
    fun `parses Wave french date with AM marker`() {
        // "2 mars 2026 9:26 AM" -> 2026-03-02T09:26:00
        assertEquals("2026-03-02T09:26:00", dateOf("2 mars 2026 9:26 AM"))
    }

    @Test
    fun `parses all Wave month abbreviations`() {
        assertEquals("2026-01-30T18:47:00", dateOf("30 janv. 2026 6:47 PM"))
        assertEquals("2026-02-19T08:33:00", dateOf("19 févr. 2026 8:33 AM"))
        assertEquals("2026-03-04T22:19:00", dateOf("4 mars 2026 10:19 PM"))
        assertEquals("2025-09-19T19:58:00", dateOf("19 sept. 2025 7:58 PM"))
        assertEquals("2025-10-28T12:33:00", dateOf("28 oct. 2025 12:33 PM"))
        assertEquals("2025-12-25T06:11:00", dateOf("25 déc. 2025 6:11 AM"))
        assertEquals("2026-02-28T12:26:00", dateOf("28 févr. 2026 12:26 PM"))
        assertEquals("2026-02-21T14:15:00", dateOf("21 févr. 2026 2:15 PM"))
        assertEquals("2026-03-02T15:15:00", dateOf("2 mars 2026 3:15 PM"))
    }

    @Test
    fun `parses case insensitive AM PM markers`() {
        // CLDR may emit "am"/"pm" lowercase on newer JDKs
        assertEquals("2026-02-19T08:33:00", dateOf("19 févr. 2026 8:33 am"))
        assertEquals("2026-03-06T20:00:00", dateOf("6 mars 2026 8:00 pm"))
    }

    @Test
    fun `falls back to ISO format from Vision pipeline`() {
        assertEquals("2026-03-06T20:00:00", dateOf("2026-03-06 20:00:00"))
    }

    @Test
    fun `returns epoch sentinel on empty date`() {
        assertEquals("1970-01-01T00:00:00", dateOf(""))
    }

    @Test
    fun `returns epoch sentinel on unparseable date`() {
        assertEquals("1970-01-01T00:00:00", dateOf("not a date at all"))
    }

    @Test
    fun `does not silently fall back to now for Wave format`() {
        // Regression guard: before the fix, Wave format returned now() -> today's date.
        val todayPrefix = java.time.LocalDate.now().toString()
        val parsed = dateOf("6 mars 2026 8:00 PM")
        assertNotEquals(
            "Wave date must not be rewritten to today's date",
            true,
            parsed.startsWith(todayPrefix)
        )
    }
}
