package com.rex.transactions.data.remote.dto

import com.google.gson.annotations.SerializedName

data class VisionRequest(
    val model: String = "gpt-4o",
    val messages: List<VisionMessage>,
    @SerializedName("max_tokens")
    val maxTokens: Int = 2000,
    val temperature: Double = 0.1
)

data class VisionMessage(
    val role: String,
    val content: List<VisionContentPart>
)

data class VisionContentPart(
    val type: String,
    val text: String? = null,
    @SerializedName("image_url")
    val imageUrl: ImageUrlContent? = null
) {
    companion object {
        fun text(value: String) = VisionContentPart(type = "text", text = value)
        fun image(base64Data: String, detail: String = "low") = VisionContentPart(
            type = "image_url",
            imageUrl = ImageUrlContent(
                url = "data:image/jpeg;base64,$base64Data",
                detail = detail
            )
        )
    }
}

data class ImageUrlContent(
    val url: String,
    val detail: String = "low"
)

data class VisionTransaction(
    @SerializedName("image_index")
    val imageIndex: Int,
    @SerializedName("transaction_id")
    val transactionId: String?,
    val amount: Double,
    val fee: Double? = null,
    val date: String?,
    val counterpart: String?,
    val phone: String? = null,
    val type: String,
    val status: String = "EFFECTUE",
    @SerializedName("is_internal")
    val isInternal: Boolean = false,
    @SerializedName("balance_after")
    val balanceAfter: Double? = null,
    val description: String? = null
)
