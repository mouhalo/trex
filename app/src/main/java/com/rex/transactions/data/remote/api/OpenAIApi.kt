package com.rex.transactions.data.remote.api

import com.rex.transactions.data.remote.dto.OpenAIRequest
import com.rex.transactions.data.remote.dto.OpenAIResponse
import com.rex.transactions.data.remote.dto.VisionRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * OpenAI API Interface
 */
interface OpenAIApi {
    
    @POST("chat/completions")
    suspend fun createChatCompletion(
        @Header("Authorization") authorization: String,
        @Header("Content-Type") contentType: String = "application/json",
        @Body request: OpenAIRequest
    ): Response<OpenAIResponse>

    @POST("chat/completions")
    suspend fun createVisionCompletion(
        @Header("Authorization") authorization: String,
        @Header("Content-Type") contentType: String = "application/json",
        @Body request: VisionRequest
    ): Response<OpenAIResponse>
}