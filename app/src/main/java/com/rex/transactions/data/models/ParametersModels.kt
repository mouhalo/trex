package com.rex.transactions.data.models

import com.google.gson.annotations.SerializedName

data class ActivationType(
    @SerializedName("dateTime")
    val dateTime: String,         // Format: "2025-05-28 14:30"
    
    @SerializedName("code")
    val code: String,            // Code 7 caractères
    
    @SerializedName("status")
    val status: String,          // "Actif" | "Expiré"
    
    @SerializedName("expirationDate")
    val expirationDate: String   // Format: "mm-aaaa"
)

data class ActivationConfig(
    @SerializedName("currentCode")
    val currentCode: String? = null,
    
    @SerializedName("expirationDate")
    val expirationDate: String? = null,
    
    @SerializedName("isDemo")
    val isDemo: Boolean = true,
    
    @SerializedName("history")
    val history: List<ActivationType> = emptyList()
)

data class ConfigurationConfig(
    @SerializedName("preferredWallets")
    val preferredWallets: List<String> = listOf("OrangeMoney", "WAVE", "FreeMoney"),

    @SerializedName("scanLimit")
    val scanLimit: Int = 30,  // 30, 300, 600, ou 2700

    /** Hard cap on pages scrolled during Wave capture. */
    @SerializedName("captureMaxPages")
    val captureMaxPages: Int = 1000,

    /** Stop capture after this many consecutive pages with no new transactions. */
    @SerializedName("captureMaxConsecutiveEmpty")
    val captureMaxConsecutiveEmpty: Int = 10
)

data class AppInfoConfig(
    @SerializedName("version")
    val version: String = "1.0.0",
    
    @SerializedName("lastUpdate")
    val lastUpdate: String = "2025-05-28"
)

data class ParametersType(
    @SerializedName("activation")
    val activation: ActivationConfig = ActivationConfig(),
    
    @SerializedName("configuration")
    val configuration: ConfigurationConfig = ConfigurationConfig(),
    
    @SerializedName("appInfo")
    val appInfo: AppInfoConfig = AppInfoConfig()
)
