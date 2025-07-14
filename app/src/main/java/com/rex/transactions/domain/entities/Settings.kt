package com.rex.transactions.domain.entities

/**
 * Settings domain entity for app configuration
 */
data class Settings(
    val id: Long = 1L,
    val captureFrequency: Long = 300L,      // Capture frequency in milliseconds
    val autoScrollDelay: Long = 1350L,      // Auto scroll delay in milliseconds
    val selectedSenders: List<String> = listOf("Orange Money", "Wave", "Wari"),
    val openaiApiKey: String = "",          // OpenAI API key for OCR
    val lastSync: String? = null,           // Last sync timestamp
    val theme: AppTheme = AppTheme.LIGHT,   // App theme
    val language: String = "fr",            // App language
    val notificationsEnabled: Boolean = true,
    val autoBackupEnabled: Boolean = false,
    val exportFormat: ExportFormat = ExportFormat.JSON
)

/**
 * App theme enum
 */
enum class AppTheme {
    LIGHT,
    DARK,
    SYSTEM
}

/**
 * Export format enum
 */
enum class ExportFormat {
    JSON,
    CSV,
    PDF
}
