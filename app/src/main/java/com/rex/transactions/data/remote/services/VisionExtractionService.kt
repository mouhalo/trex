package com.rex.transactions.data.remote.services

import android.graphics.Bitmap
import android.util.Base64
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.rex.transactions.data.remote.api.OpenAIApi
import com.rex.transactions.data.remote.dto.*
import timber.log.Timber
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VisionExtractionService @Inject constructor(
    private val openAIApi: OpenAIApi,
    private val gson: Gson
) {
    companion object {
        private const val BATCH_SIZE = 5
        private const val MODEL = "gpt-4o"

        fun buildVisionPrompt(imageCount: Int): String = """
Tu es un extracteur de donnees de transactions financieres Wave (Senegal).
Je t'envoie $imageCount captures d'ecran de modals de detail de l'application Wave.
Chaque image correspond a UNE transaction.

REGLES D'EXTRACTION :
1. Le "." dans les montants est un separateur de MILLIERS, pas de decimales (5.000F = 5000 FCFA, 300.000F = 300000 FCFA)
2. Si le montant en header est partiellement masque, utilise le champ "Montant recu" ou deduis-le des details visibles
3. Les transactions "Transfert vers coffre" ou "Transfert depuis coffre" sont INTERNES : is_internal = true
4. Le statut peut etre "Effectue" ou "Annule"

TYPES DE TRANSACTIONS :
- ENVOI_P2P : "A [nom] [telephone]"
- RECEPTION_P2P : "De [nom] [telephone]"
- PAIEMENT_MARCHAND : "Paiement [nom marchand]"
- PAIEMENT_FACTURE : "Paye SEN'EAU/Senelec/Rapido [ref]"
- ACHAT_CREDIT : "Achat credit pour le [telephone]"
- ACHAT_CARTE : "Achat chez [marchand]"
- VIREMENT_BANCAIRE : "Virement bancaire vers/du ••[4 chiffres]"
- CODE_WOYOFAL : "Code Woyofal: [numeros]"
- COFFRE_DEPOT : "Transfert vers coffre"
- COFFRE_RETRAIT : "Transfert depuis coffre"

FORMAT JSON STRICT - retourne exactement $imageCount elements :
[{"image_index":1,"transaction_id":"T_XXX ou pct-XXX (null si coffre)","amount":5000,"fee":100,"date":"YYYY-MM-DD HH:mm","counterpart":"Nom","phone":"77 XXX XX XX ou null","type":"ENVOI_P2P","status":"EFFECTUE","is_internal":false,"balance_after":13611,"description":"texte descriptif"}]

CHAMPS :
- transaction_id : champ "ID de transaction" du modal. null pour coffre
- amount : montant ABSOLU en FCFA sans signe ni "F". 5.000F = 5000
- fee : champ "Frais". 0 si "0F", null si absent
- date : format "YYYY-MM-DD HH:mm". Convertir "19 fevr. 2026 6:19 PM" en "2026-02-19 18:19"
- counterpart : destinataire/expediteur/marchand
- phone : numero telephone si visible, sinon null
- type : un des types ci-dessus
- status : "EFFECTUE" ou "ANNULE"
- is_internal : true si coffre uniquement
- balance_after : "Nouveau solde" en FCFA
- description : texte sous le montant principal
""".trimIndent()

        fun parseVisionResponse(content: String, gson: Gson): List<VisionTransaction> {
            var cleaned = content.trim()
            if (cleaned.startsWith("```json")) cleaned = cleaned.removePrefix("```json").trim()
            if (cleaned.startsWith("```")) cleaned = cleaned.removePrefix("```").trim()
            if (cleaned.endsWith("```")) cleaned = cleaned.removeSuffix("```").trim()

            if (!cleaned.startsWith("[")) {
                val idx = cleaned.indexOf("[")
                if (idx > 0) cleaned = cleaned.substring(idx)
            }

            if (!cleaned.endsWith("]")) {
                val lastObj = cleaned.lastIndexOf("}")
                if (lastObj > 0) cleaned = cleaned.substring(0, lastObj + 1) + "]"
            }

            return try {
                val type = object : TypeToken<List<VisionTransaction>>() {}.type
                gson.fromJson(cleaned, type)
            } catch (e: Exception) {
                Timber.w(e, "Full parse failed, attempting object-by-object recovery")
                recoverPartialJson(cleaned, gson)
            }
        }

        private fun recoverPartialJson(content: String, gson: Gson): List<VisionTransaction> {
            val results = mutableListOf<VisionTransaction>()
            val pattern = Regex("""\{[^}]*"image_index"\s*:\s*\d+[^}]*\}""")
            pattern.findAll(content).forEach { match ->
                try {
                    results.add(gson.fromJson(match.value, VisionTransaction::class.java))
                } catch (_: Exception) {}
            }
            return results
        }
    }

    suspend fun extractFromScreenshots(
        screenshots: List<Bitmap>,
        apiKey: String
    ): List<VisionTransaction> {
        if (screenshots.isEmpty()) return emptyList()

        val batches = screenshots.chunked(BATCH_SIZE)
        val allTransactions = mutableListOf<VisionTransaction>()

        batches.forEachIndexed { batchIdx, batch ->
            Timber.d("Vision batch ${batchIdx + 1}/${batches.size}: ${batch.size} images")
            try {
                val result = sendBatch(batch, apiKey)
                allTransactions.addAll(result)
            } catch (e: Exception) {
                Timber.e(e, "Vision batch ${batchIdx + 1} failed")
            }
        }

        return allTransactions
    }

    private suspend fun sendBatch(
        screenshots: List<Bitmap>,
        apiKey: String
    ): List<VisionTransaction> {
        val contentParts = mutableListOf<VisionContentPart>()
        contentParts.add(VisionContentPart.text(buildVisionPrompt(screenshots.size)))

        screenshots.forEach { bitmap ->
            val base64 = bitmapToBase64(bitmap)
            contentParts.add(VisionContentPart.image(base64))
        }

        val request = VisionRequest(
            model = MODEL,
            messages = listOf(VisionMessage(role = "user", content = contentParts)),
            maxTokens = 300 * screenshots.size,
            temperature = 0.1
        )

        val response = openAIApi.createVisionCompletion(
            authorization = "Bearer $apiKey",
            request = request
        )

        if (!response.isSuccessful) {
            throw RuntimeException("Vision API error: ${response.code()} - ${response.message()}")
        }

        val content = response.body()?.choices?.firstOrNull()?.message?.content
            ?: throw RuntimeException("Empty Vision API response")

        Timber.d("Vision response received (${content.length} chars)")
        return parseVisionResponse(content, gson)
    }

    private fun bitmapToBase64(bitmap: Bitmap): String {
        // Resize to max 540px wide (half screen) - sufficient for Vision to read text
        val maxWidth = 540
        val scaled = if (bitmap.width > maxWidth) {
            val ratio = maxWidth.toFloat() / bitmap.width
            val newHeight = (bitmap.height * ratio).toInt()
            Bitmap.createScaledBitmap(bitmap, maxWidth, newHeight, true)
        } else {
            bitmap
        }
        val stream = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 70, stream)
        if (scaled !== bitmap) scaled.recycle()
        val base64 = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
        Timber.d("Image encoded: ${base64.length / 1024}KB base64")
        return base64
    }
}
