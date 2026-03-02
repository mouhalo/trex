package com.rex.transactions.automation.validation

import com.rex.transactions.data.remote.dto.VisionTransaction
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class TransactionConformityCheckerTest {
    private lateinit var checker: TransactionConformityChecker

    @Before
    fun setup() {
        checker = TransactionConformityChecker()
    }

    @Test
    fun `valid P2P transaction passes conformity`() {
        val tx = VisionTransaction(imageIndex = 1, transactionId = "T_ABC", amount = 10000.0, date = "2026-02-28 17:01", counterpart = "Jean Dupont", type = "ENVOI_P2P", status = "EFFECTUE", isInternal = false)
        val result = checker.check(listOf(tx), emptySet())
        assertEquals(1, result.conforme.size)
        assertEquals(0, result.rejected.size)
    }

    @Test
    fun `coffre transaction is rejected`() {
        val tx = VisionTransaction(imageIndex = 1, transactionId = null, amount = 300000.0, date = "2026-02-08 16:13", counterpart = null, type = "COFFRE_DEPOT", status = "EFFECTUE", isInternal = true)
        val result = checker.check(listOf(tx), emptySet())
        assertEquals(0, result.conforme.size)
        assertEquals(1, result.rejected.size)
        assertTrue(result.rejected[0].reason.contains("interne"))
    }

    @Test
    fun `cancelled transaction is rejected`() {
        val tx = VisionTransaction(imageIndex = 1, transactionId = "pct-22t8e4x801s04", amount = 2300.0, date = "2026-02-04 16:15", counterpart = "GOOGLE", type = "ACHAT_CARTE", status = "ANNULE", isInternal = false)
        val result = checker.check(listOf(tx), emptySet())
        assertEquals(0, result.conforme.size)
        assertTrue(result.rejected[0].reason.contains("annul"))
    }

    @Test
    fun `missing transaction ID is rejected`() {
        val tx = VisionTransaction(imageIndex = 1, transactionId = null, amount = 5000.0, date = "2026-02-19 18:19", counterpart = "Jean", type = "ENVOI_P2P", status = "EFFECTUE", isInternal = false)
        val result = checker.check(listOf(tx), emptySet())
        assertEquals(0, result.conforme.size)
    }

    @Test
    fun `already captured transaction is rejected`() {
        val tx = VisionTransaction(imageIndex = 1, transactionId = "T_ABC", amount = 5000.0, date = "2026-02-19 18:19", counterpart = "Jean", type = "ENVOI_P2P", status = "EFFECTUE", isInternal = false)
        val result = checker.check(listOf(tx), setOf("T_ABC"))
        assertEquals(0, result.conforme.size)
        assertTrue(result.rejected[0].reason.contains("deja"))
    }

    @Test
    fun `zero amount is rejected`() {
        val tx = VisionTransaction(imageIndex = 1, transactionId = "T_ABC", amount = 0.0, date = "2026-02-19 18:19", counterpart = "Jean", type = "ENVOI_P2P", status = "EFFECTUE", isInternal = false)
        val result = checker.check(listOf(tx), emptySet())
        assertEquals(0, result.conforme.size)
    }

    @Test
    fun `toExtractedData maps correctly`() {
        val tx = VisionTransaction(imageIndex = 1, transactionId = "T_ABC", amount = 10100.0, date = "2026-02-28 17:01", counterpart = "Adja M F", phone = "77 547 54 02", type = "ENVOI_P2P", status = "EFFECTUE", isInternal = false)
        val data = checker.toExtractedData(tx)
        assertEquals("10100", data.amount)
        assertEquals("Adja M F", data.recipient)
        assertEquals("T_ABC", data.reference)
        assertEquals(com.rex.transactions.automation.models.TransactionType.SENT, data.type)
    }
}
