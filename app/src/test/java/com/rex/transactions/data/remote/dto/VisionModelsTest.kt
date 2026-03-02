package com.rex.transactions.data.remote.dto

import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class VisionModelsTest {
    private val gson = Gson()

    @Test
    fun `VisionContentPart text factory creates correct structure`() {
        val part = VisionContentPart.text("Hello")
        assertEquals("text", part.type)
        assertEquals("Hello", part.text)
        assertNull(part.imageUrl)
    }

    @Test
    fun `VisionContentPart image factory creates correct structure`() {
        val part = VisionContentPart.image("abc123base64")
        assertEquals("image_url", part.type)
        assertNull(part.text)
        assertNotNull(part.imageUrl)
        assertTrue(part.imageUrl!!.url.startsWith("data:image/jpeg;base64,"))
    }

    @Test
    fun `VisionRequest serializes correctly for API`() {
        val request = VisionRequest(
            messages = listOf(
                VisionMessage(
                    role = "user",
                    content = listOf(
                        VisionContentPart.text("Extract transactions"),
                        VisionContentPart.image("base64data")
                    )
                )
            )
        )
        val json = gson.toJson(request)
        assertTrue(json.contains("\"model\":\"gpt-4o\""))
        assertTrue(json.contains("\"type\":\"text\""))
        assertTrue(json.contains("\"type\":\"image_url\""))
        assertTrue(json.contains("\"max_tokens\":2000"))
    }

    @Test
    fun `VisionTransaction deserializes from API response`() {
        val json = """{"image_index":1,"transaction_id":"T_FKGLKLX2ELTRZPCH","amount":10100,"fee":100,"date":"2026-02-28 17:01","counterpart":"Adja M F","phone":"77 547 54 02","type":"ENVOI_P2P","status":"EFFECTUE","is_internal":false,"balance_after":6583,"description":"A Adja M F 77 547 54 02"}"""
        val tx = gson.fromJson(json, VisionTransaction::class.java)
        assertEquals(1, tx.imageIndex)
        assertEquals("T_FKGLKLX2ELTRZPCH", tx.transactionId)
        assertEquals(10100.0, tx.amount, 0.01)
        assertEquals("ENVOI_P2P", tx.type)
        assertFalse(tx.isInternal)
    }

    @Test
    fun `VisionTransaction handles coffre with null fields`() {
        val json = """{"image_index":1,"transaction_id":null,"amount":300000,"date":"2026-02-08 16:13","counterpart":null,"type":"COFFRE_DEPOT","status":"EFFECTUE","is_internal":true,"balance_after":2649,"description":"Transfert vers coffre"}"""
        val tx = gson.fromJson(json, VisionTransaction::class.java)
        assertNull(tx.transactionId)
        assertTrue(tx.isInternal)
        assertEquals("COFFRE_DEPOT", tx.type)
    }
}
