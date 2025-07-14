package com.rex.transactions.domain.usecase

import com.rex.transactions.data.models.ParametersType
import com.rex.transactions.services.SettingsService
import javax.inject.Inject

class GetSettingsUseCase @Inject constructor(
    private val settingsService: SettingsService
) {
    suspend fun execute(): ParametersType {
        return settingsService.loadParameters()
    }
    
    fun getPreferredWallets(): List<String> {
        return settingsService.getPreferredWallets()
    }
    
    fun getScanLimit(): Int {
        return settingsService.getScanLimit()
    }
    
    fun isInDemoMode(): Boolean {
        return settingsService.isInDemoMode()
    }
}
