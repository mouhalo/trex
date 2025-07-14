package com.rex.transactions.data.remote.dto

import com.google.gson.annotations.SerializedName

/**
 * OpenAI API Response models
 */
data class OpenAIResponse(
    val choices: List<OpenAIChoice>
)

data class OpenAIChoice(
    val message: OpenAIMessage,
    @SerializedName("finish_reason")
    val finishReason: String? = null
)

data class OpenAIMessage(
    val content: String
)

/**
 * OpenAI API Request models
 */
data class OpenAIRequest(
    val model: String,
    val messages: List<OpenAIRequestMessage>,
    @SerializedName("max_tokens")
    val maxTokens: Int,
    val temperature: Double = 0.7
)

data class OpenAIRequestMessage(
    val role: String,
    val content: String
)

/**
 * Extracted transaction from OpenAI
 */
data class ExtractedTransaction(
    val montant: Double = 0.0,
    val date: String = "",
    val destinataire: String = "",
    val reference: String = "",
    val sens: String = "sortie", // "entree" | "sortie"
    @SerializedName("service_ou_app")
    val serviceOuApp: String = "",
    val error: String? = null
)