package com.rex.transactions.data.local.database.entities

import org.junit.Assert.*
import org.junit.Test

class CaptureHistoryEntityTest {
    @Test
    fun `create capture history entity with all fields`() {
        val entity = CaptureHistoryEntity(
            transactionReference = "T_FKGLKLX2ELTRZPCH",
            amount = 10100.0,
            transactionDate = "2026-02-28 17:01",
            direction = "ENVOI_P2P",
            recipient = "Adja M F",
            captureSessionId = "session-001",
            capturedAt = "2026-03-02T10:00:00",
            pageIndex = 0
        )
        assertEquals("T_FKGLKLX2ELTRZPCH", entity.transactionReference)
        assertEquals(10100.0, entity.amount, 0.01)
        assertEquals(0, entity.pageIndex)
    }

    @Test
    fun `create capture session entity with defaults`() {
        val entity = CaptureSessionEntity(
            id = "session-001",
            startedAt = "2026-03-02T10:00:00"
        )
        assertEquals("IN_PROGRESS", entity.status)
        assertEquals(0, entity.transactionsFound)
        assertNull(entity.endedAt)
    }

    @Test
    fun `capture history entity default id is zero`() {
        val entity = CaptureHistoryEntity(
            transactionReference = "T_TEST",
            amount = 5000.0,
            transactionDate = "2026-01-01 12:00",
            direction = "RECEPTION_P2P",
            captureSessionId = "s1",
            capturedAt = "2026-01-01T12:00:00",
            pageIndex = 1
        )
        assertEquals(0L, entity.id)
    }
}
