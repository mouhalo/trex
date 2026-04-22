package com.rex.transactions.capture.local

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ModalTextParserTest {
    private lateinit var parser: ModalTextParser

    @Before
    fun setup() {
        parser = ModalTextParser()
    }

    @Test
    fun `parse ENVOI_P2P`() {
        val texts = listOf(
            "-15.150F", "À CHEIKH A K D A 77 447 57 78", "Annuler", "Partager",
            "Montant reçu", "15.000F", "Statut", "Effectué", "Frais", "150F",
            "Date et heure", "6 mars 2026 8:00 PM", "Nouveau solde", "7.884F",
            "ID de transaction", "T_ONDFEWPHPMFR5NHN",
            "En partenariat avec Wave Digital Finance."
        )
        val r = parser.parse(texts)!!
        assertEquals(ModalTextParser.WaveTransactionType.ENVOI_P2P, r.type)
        assertEquals(15150L, r.amount)
        assertEquals("T_ONDFEWPHPMFR5NHN", r.transactionId)
        assertEquals("77 447 57 78", r.phone)
        assertEquals("CHEIKH A K D A", r.counterpart)
        assertEquals("EFFECTUE", r.status)
        assertEquals(150L, r.fee)
        assertEquals(7884L, r.balanceAfter)
        assertFalse(r.isInternal)
    }

    @Test
    fun `parse RECEPTION_P2P`() {
        val texts = listOf(
            "20.000F", "De Sylvie P 77 558 80 28", "Partager",
            "Montant reçu", "20.000F", "Statut", "Effectué", "Frais", "200F",
            "Date et heure", "2 mars 2026 3:15 PM", "Nouveau solde", "31.383F",
            "ID de transaction", "T_OSPVQ6C5WJAZFPGT",
            "En partenariat avec Wave Digital Finance."
        )
        val r = parser.parse(texts)!!
        assertEquals(ModalTextParser.WaveTransactionType.RECEPTION_P2P, r.type)
        assertEquals(20000L, r.amount)
        assertEquals("T_OSPVQ6C5WJAZFPGT", r.transactionId)
        assertEquals("77 558 80 28", r.phone)
        assertEquals("Sylvie P", r.counterpart)
        assertFalse(r.isInternal)
    }

    @Test
    fun `parse PAIEMENT_MARCHAND`() {
        val texts = listOf(
            "-25.733F", "Paiement Clinique Medic'Kane", "Partager",
            "Statut", "Effectué", "Frais", "0F",
            "Date et heure", "25 févr. 2026 4:24 PM", "Nouveau solde", "10.488F",
            "ID de transaction", "T_5IO5PBLWU6YCBH4F",
            "En partenariat avec Wave Digital Finance."
        )
        val r = parser.parse(texts)!!
        assertEquals(ModalTextParser.WaveTransactionType.PAIEMENT_MARCHAND, r.type)
        assertEquals(25733L, r.amount)
        assertEquals("Clinique Medic'Kane", r.counterpart)
        assertEquals(0L, r.fee)
        assertFalse(r.isInternal)
    }

    @Test
    fun `parse COFFRE is internal`() {
        val texts = listOf(
            "20.000F", "Transfert depuis coffre", "Partager",
            "Statut", "Effectué", "Date et heure", "2 mars 2026 9:26 AM",
            "Nouveau solde compte principal", "31.383F", "Nouveau solde coffre", "67.000F",
            "En partenariat avec Wave Digital Finance."
        )
        val r = parser.parse(texts)!!
        assertEquals(ModalTextParser.WaveTransactionType.COFFRE, r.type)
        assertTrue(r.isInternal)
        assertNull(r.transactionId)
        assertEquals(67000L, r.cofferBalance)
        assertEquals(31383L, r.balanceAfter)
    }

    @Test
    fun `parse CADEAU_WAVE is internal`() {
        val texts = listOf(
            "50F", "Cadeau Wave \uD83C\uDF81", "Partager",
            "En partenariat avec Wave Digital Finance."
        )
        val r = parser.parse(texts)!!
        assertEquals(ModalTextParser.WaveTransactionType.CADEAU_WAVE, r.type)
        assertTrue(r.isInternal)
        assertEquals(50L, r.amount)
    }

    @Test
    fun `parse CODE_WOYOFAL`() {
        val texts = listOf(
            "-8.000F", "Code Woyofal: 3088 3814 2986 0244 8128\n(57.2 kWh)", "Partager",
            "Statut", "Effectué", "Frais", "0F",
            "Date et heure", "19 sept. 2025 7:58 PM", "Nouveau solde", "12.951F",
            "Numéro de compteur", "14411108641", "Quantité d'énergie", "57.2kWh",
            "Code Woyofal", "308838142986024481288",
            "ID de la Transaction Wave", "T_JN4D3UVMGGEAZNCJ",
            "En partenariat avec Wave Digital Finance."
        )
        val r = parser.parse(texts)!!
        assertEquals(ModalTextParser.WaveTransactionType.CODE_WOYOFAL, r.type)
        assertEquals(8000L, r.amount)
        assertEquals("T_JN4D3UVMGGEAZNCJ", r.transactionId)
        assertEquals("14411108641", r.meterNumber)
        assertEquals("57.2kWh", r.energyQuantity)
        assertFalse(r.isInternal)
    }

    @Test
    fun `parse PAIEMENT_FACTURE_SENEAU`() {
        val texts = listOf(
            "-4.243F", "Payé SEN'EAU 115011546620", "Partager",
            "Statut", "Effectué", "Frais", "0F",
            "Date et heure", "19 févr. 2026 8:33 AM", "Nouveau solde", "21.511F",
            "Référence client", "115011546620", "Numéro de facture", "1152602009153",
            "Référence de transaction", "14365960",
            "ID de la Transaction Wave", "T_KIEN6ACWUGAQHQWA",
            "En partenariat avec Wave Digital Finance."
        )
        val r = parser.parse(texts)!!
        assertEquals(ModalTextParser.WaveTransactionType.PAIEMENT_FACTURE, r.type)
        assertEquals(4243L, r.amount)
        assertEquals("T_KIEN6ACWUGAQHQWA", r.transactionId)
        assertEquals("115011546620", r.clientReference)
        assertEquals("1152602009153", r.invoiceNumber)
        assertEquals("14365960", r.transactionReference)
        assertFalse(r.isInternal)
    }

    @Test
    fun `parse VIREMENT_BANCAIRE_OUT`() {
        val texts = listOf(
            "-70.500F", "Virement bancaire vers \u2022\u20225884", "Partager",
            "Nom de banque", "UBA", "Statut", "Effectué", "Frais", "500F",
            "Date et heure", "4 mars 2026 10:19 PM", "Nouveau solde", "58.784F",
            "ID de la Transaction Wave", "LIAT_sn_2Ng5lYqVGQea",
            "En partenariat avec Wave Digital Finance."
        )
        val r = parser.parse(texts)!!
        assertEquals(ModalTextParser.WaveTransactionType.VIREMENT_BANCAIRE_OUT, r.type)
        assertEquals(70500L, r.amount)
        assertEquals("UBA", r.bankName)
        assertEquals(500L, r.fee)
        assertEquals("LIAT_sn_2Ng5lYqVGQea", r.transactionId)
        assertFalse(r.isInternal)
    }

    @Test
    fun `parse RETRAIT`() {
        val texts = listOf(
            "-3.000F", "Retrait", "Partager",
            "Montant retiré", "3.000F", "Frais", "0F", "Statut", "Effectué",
            "Nom de l'agent", "Khadija Multi-Services (KMS) (A18002_SN0)",
            "Date et heure", "21 févr. 2026 2:15 PM", "Nouveau solde", "899.401F",
            "ID de transaction", "ATX_5OB7TSZKSBJBK7LC",
            "En partenariat avec Wave Digital Finance."
        )
        val r = parser.parse(texts)!!
        assertEquals(ModalTextParser.WaveTransactionType.RETRAIT, r.type)
        assertEquals(3000L, r.amount)
        assertEquals("Khadija Multi-Services (KMS) (A18002_SN0)", r.agentName)
        assertEquals("ATX_5OB7TSZKSBJBK7LC", r.transactionId)
        assertFalse(r.isInternal)
    }

    @Test
    fun `parse ACHAT_CARTE`() {
        val texts = listOf(
            "-5.280F", "\uD83D\uDD32 Achat chez GOOGLE *TikTok Videos g.co/helppay#US", "Partager",
            "Statut", "Effectué", "Date et heure", "30 janv. 2026 6:47 PM",
            "Solde de carte prépayée", "1.811F",
            "Marchand", "GOOGLE *TikTok Videos g.co/helppay#US",
            "ID de transaction", "pct-22q3m6b981f0t",
            "Numéro de carte", "***1906",
            "En partenariat avec Wave Digital Finance."
        )
        val r = parser.parse(texts)!!
        assertEquals(ModalTextParser.WaveTransactionType.ACHAT_CARTE, r.type)
        assertEquals(5280L, r.amount)
        assertEquals("GOOGLE *TikTok Videos g.co/helppay#US", r.merchantName)
        assertEquals("pct-22q3m6b981f0t", r.transactionId)
        assertEquals("***1906", r.cardNumber)
        assertEquals(1811L, r.prepaidCardBalance)
        assertFalse(r.isInternal)
    }

    @Test
    fun `parse ACHAT_CREDIT`() {
        val texts = listOf(
            "-4.000F", "Achat crédit pour le 77 730 12 21", "Partager",
            "Statut", "Effectué", "Frais", "0F",
            "Date et heure", "28 oct. 2025 12:33 PM", "Nouveau solde", "3.208F",
            "ID de la Transaction Wave", "T_J5HPHMSCX7RZZ4FV",
            "En partenariat avec Wave Digital Finance."
        )
        val r = parser.parse(texts)!!
        assertEquals(ModalTextParser.WaveTransactionType.ACHAT_CREDIT, r.type)
        assertEquals(4000L, r.amount)
        assertEquals("77 730 12 21", r.phone)
        assertEquals("T_J5HPHMSCX7RZZ4FV", r.transactionId)
        assertFalse(r.isInternal)
    }

    @Test
    fun `parse TRANSFERT_CARTE is internal`() {
        val texts = listOf(
            "-5.100F", "Transfert vers carte prépayée", "Partager",
            "Statut", "Effectué", "Date et heure", "28 févr. 2026 12:26 PM",
            "Nouveau solde compte principal", "3.683F", "Solde de carte prépayée", "6.291F"
        )
        val r = parser.parse(texts)!!
        assertEquals(ModalTextParser.WaveTransactionType.TRANSFERT_CARTE, r.type)
        assertTrue(r.isInternal)
        assertEquals(5100L, r.amount)
        assertEquals(3683L, r.balanceAfter)
        assertEquals(6291L, r.prepaidCardBalance)
    }

    @Test
    fun `parse STATUS_ANNULE`() {
        val texts = listOf(
            "-3.000F", "Payé Woyofal 14385289831", "Partager",
            "Statut", "Annulé", "Frais", "0F",
            "Date et heure", "25 déc. 2025 6:11 AM", "Nouveau solde", "25.305F",
            "Numéro de compteur", "14385289831",
            "ID de la Transaction Wave", "T_5QY67AUEHPA6NHDJ",
            "En partenariat avec Wave Digital Finance."
        )
        val r = parser.parse(texts)!!
        assertEquals("ANNULE", r.status)
        assertEquals(ModalTextParser.WaveTransactionType.CODE_WOYOFAL, r.type)
    }

    @Test
    fun `parse returns null for empty list`() {
        assertNull(parser.parse(emptyList()))
    }

    @Test
    fun `parse returns null for no amount`() {
        assertNull(parser.parse(listOf("Hello", "World")))
    }

    @Test
    fun `parseAmount extracts correct values`() {
        assertEquals(15150L, parser.parseAmount("15.150F"))
        assertEquals(100000L, parser.parseAmount("100.000F"))
        assertEquals(50L, parser.parseAmount("50F"))
        assertEquals(5000L, parser.parseAmount("-5.000F"))
        assertEquals(0L, parser.parseAmount("0F"))
    }

    @Test
    fun `parse real Wave modal with equals separator between labels and values`() {
        // Actual Wave UI emits "=" as a text node between each label and its
        // value. Regression guard for bug where date was extracted as "=".
        val texts = listOf(
            "-2.500F", "Paiement Lavage pro", "Partager",
            "Statut", "=", "✅ Effectué",
            "Frais", "=", "0F",
            "Date et heure", "=", "20 avr. 2026 5:44 PM",
            "Nouveau solde", "=", "12.500F",
            "ID de transaction", "=", "T_TLD6Z65BQXEHLMN7",
            "En partenariat avec Wave Digital Finance."
        )
        val r = parser.parse(texts)!!
        assertEquals(ModalTextParser.WaveTransactionType.PAIEMENT_MARCHAND, r.type)
        assertEquals(2500L, r.amount)
        assertEquals("20 avr. 2026 5:44 PM", r.date)
        assertEquals("EFFECTUE", r.status)
        assertEquals(0L, r.fee)
        assertEquals(12500L, r.balanceAfter)
        assertEquals("T_TLD6Z65BQXEHLMN7", r.transactionId)
    }

    @Test
    fun `parse falls back to regex when Date label is missing`() {
        // Simulates a Wave UI variant where "Date et heure" label is absent
        // but the date text is still present in the modal.
        val texts = listOf(
            "-1.000F", "Paiement Test Shop", "Partager",
            "Statut", "Effectué",
            "15 avr. 2026 10:30 AM",
            "ID de transaction", "T_ABC123"
        )
        val r = parser.parse(texts)!!
        assertEquals("15 avr. 2026 10:30 AM", r.date)
    }

    @Test
    fun `classifyType detects types correctly`() {
        assertEquals(ModalTextParser.WaveTransactionType.ENVOI_P2P, parser.classifyType("À CHEIKH 77 447 57 78"))
        assertEquals(ModalTextParser.WaveTransactionType.RECEPTION_P2P, parser.classifyType("De Sylvie P 77 558 80 28"))
        assertEquals(ModalTextParser.WaveTransactionType.PAIEMENT_MARCHAND, parser.classifyType("Paiement Clinique Medic'Kane"))
        assertEquals(ModalTextParser.WaveTransactionType.COFFRE, parser.classifyType("Transfert depuis coffre"))
        assertEquals(ModalTextParser.WaveTransactionType.CADEAU_WAVE, parser.classifyType("Cadeau Wave \uD83C\uDF81"))
        assertEquals(ModalTextParser.WaveTransactionType.RETRAIT, parser.classifyType("Retrait"))
        assertEquals(ModalTextParser.WaveTransactionType.VIREMENT_BANCAIRE_OUT, parser.classifyType("Virement bancaire vers \u2022\u20225884"))
        assertEquals(ModalTextParser.WaveTransactionType.ACHAT_CREDIT, parser.classifyType("Achat crédit pour le 77 730 12 21"))
        assertEquals(ModalTextParser.WaveTransactionType.PAIEMENT_FACTURE, parser.classifyType("Payé SEN'EAU 115011546620"))
        assertEquals(ModalTextParser.WaveTransactionType.CODE_WOYOFAL, parser.classifyType("Payé Woyofal 14385289831"))
    }
}
