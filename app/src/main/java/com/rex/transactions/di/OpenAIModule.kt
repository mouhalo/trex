package com.rex.transactions.di

import com.google.gson.Gson
import com.rex.transactions.data.remote.api.OpenAIApi
import com.rex.transactions.data.remote.services.VisionExtractionService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object OpenAIModule {
    
    @Provides
    @Singleton
    @Named("openai_okhttp")
    fun provideOpenAIOkHttpClient(): OkHttpClient {
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        
        return OkHttpClient.Builder()
            .addInterceptor(loggingInterceptor)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build()
    }
    
    @Provides
    @Singleton
    @Named("openai_retrofit")
    fun provideOpenAIRetrofit(
        @Named("openai_okhttp") okHttpClient: OkHttpClient,
        gson: Gson  // Utilise le Gson du NetworkModule
    ): Retrofit {
        return Retrofit.Builder()
            .baseUrl("https://api.openai.com/v1/")
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
    }
    
    @Provides
    @Singleton
    fun provideOpenAIApi(@Named("openai_retrofit") retrofit: Retrofit): OpenAIApi {
        return retrofit.create(OpenAIApi::class.java)
    }

    @Provides
    @Singleton
    fun provideVisionExtractionService(
        openAIApi: OpenAIApi,
        gson: Gson
    ): VisionExtractionService = VisionExtractionService(openAIApi, gson)
}