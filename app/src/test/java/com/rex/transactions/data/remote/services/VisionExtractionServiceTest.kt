package com.rex.transactions.data.remote.services

import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class VisionExtractionServiceTest {
    private val gson = Gson()

    @Test
    fun `buildVisionPrompt includes correct number of images`() {
        val prompt = VisionExtractionService.buildVisionPrompt(5)
        assertTrue(prompt.contains("5 captures"))
        assertTrue(prompt.contains("ENVOI_P2P"))
        assertTrue(prompt.contains("COFFRE_DEPOT"))
        assertTrue(prompt.contains("exactement 5 elements"))
    }

    @Test
    fun `parseVisionResponse extracts valid transactions`() {
        val json = """[
            {"image_index":1,"transaction_id":"T_ABC","amount":5000,"date":"2026-02-19 18:19","counterpart":"Jean","type":"ENVOI_P2P","status":"EFFECTUE","is_internal":false},
            {"image_index":2,"transaction_id":null,"amount":300000,"date":"2026-02-08 16:13","counterpart":null,"type":"COFFRE_DEPOT","status":"EFFECTUE","is_internal":true}
        ]"""
        val transactions = VisionExtractionService.parseVisionResponse(json, gson)
        assertEquals(2, transactions.size)
        assertEquals("T_ABC", transactions[0].transactionId)
        assertTrue(transactions[1].isInternal)
    }

    @Test
    fun `parseVisionResponse handles markdown wrapped JSON`() {
        val json = "```json\n[{\"image_index\":1,\"transaction_id\":\"T_ABC\",\"amount\":5000,\"date\":\"2026-02-19 18:19\",\"counterpart\":\"Jean\",\"type\":\"ENVOI_P2P\",\"status\":\"EFFECTUE\",\"is_internal\":false}]\n```"
        val transactions = VisionExtractionService.parseVisionResponse(json, gson)
        assertEquals(1, transactions.size)
    }

    @Test
    fun `parseVisionResponse handles truncated JSON gracefully`() {
        val truncatedJson = """[{"image_index":1,"transaction_id":"T_ABC","amount":5000,"date":"2026-02-19 18:19","counterpart":"Jean","type":"ENVOI_P2P","status":"EFFECTUE","is_internal":false},{"image_index":2,"transaction_id":"T_DEF","amount":2900,"date":"2026-02-"""
        val transactions = VisionExtractionService.parseVisionResponse(truncatedJson, gson)
        assertTrue(transactions.isNotEmpty())
        assertEquals("T_ABC", transactions[0].transactionId)
    }
}
