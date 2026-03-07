package com.rex.transactions.automation.engine

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.view.accessibility.AccessibilityNodeInfo
import com.rex.transactions.automation.service.AutomationAccessibilityService
import com.rex.transactions.automation.utils.RetryUtils
import kotlinx.coroutines.delay
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Main automation engine using AccessibilityService
 * This is the production version that works with AccessibilityService
 */
@Singleton
class AutomationEngine @Inject constructor(
    private val context: Context,
    private val config: UiAutomatorConfig = UiAutomatorConfig()
) {
    
    private val accessibilityService: AutomationAccessibilityService?
        get() = AutomationAccessibilityService.getInstance()
    
    /**
     * Initialize the automation engine
     */
    fun initialize(): Boolean {
        return try {
            // Check if accessibility service is enabled
            val isEnabled = accessibilityService != null
            
            if (!isEnabled) {
                Timber.e("Accessibility service not enabled")
                // Could prompt user to enable it
                return false
            }
            
            Timber.d("Automation engine initialized")
            true
        } catch (e: Exception) {
            Timber.e(e, "Failed to initialize automation engine")
            false
        }
    }
    
    /**
     * Launch an app by package name
     */
    suspend fun launchApp(packageName: String): Boolean {
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                
                // Wait for app to launch
                delay(config.waitTimeout)
                
                // Verify app is running by checking current package
                val currentPackage = getCurrentPackageName()
                currentPackage == packageName
            } else {
                Timber.e("No launch intent found for package: $packageName")
                false
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to launch app: $packageName")
            false
        }
    }
    
    /**
     * Check if an app is currently running in foreground
     */
    fun isAppRunning(packageName: String): Boolean {
        return getCurrentPackageName() == packageName
    }
    
    /**
     * Get current foreground package name
     */
    private fun getCurrentPackageName(): String? {
        return try {
            val rootNode = accessibilityService?.rootInActiveWindow
            rootNode?.packageName?.toString()
        } catch (e: Exception) {
            Timber.e(e, "Failed to get current package name")
            null
        }
    }
    
    /**
     * Find UI element by various strategies
     */
    fun findElement(
        strategy: SelectorStrategy,
        value: String,
        @Suppress("UNUSED_PARAMETER")
        timeout: Long = config.elementWaitTime
    ): AccessibilityNodeInfo? {
        val service = accessibilityService ?: return null
        
        return when (strategy) {
            SelectorStrategy.RESOURCE_ID -> {
                service.findElementsById(value).firstOrNull()
            }
            SelectorStrategy.TEXT -> {
                service.findElementsByText(value).firstOrNull()
            }
            SelectorStrategy.TEXT_CONTAINS -> {
                service.findElementsByText(value).firstOrNull()
            }
            SelectorStrategy.CLASS_NAME -> {
                service.findElementsByClassName(value).firstOrNull()
            }
            else -> {
                Timber.w("Unsupported selector strategy: $strategy")
                null
            }
        }
    }

    /**
     * Find multiple UI elements
     */
    fun findElements(
        strategy: SelectorStrategy,
        value: String
    ): List<AccessibilityNodeInfo> {
        val service = accessibilityService ?: return emptyList()

        return when (strategy) {
            SelectorStrategy.RESOURCE_ID -> {
                service.findElementsById(value)
            }
            SelectorStrategy.TEXT, SelectorStrategy.TEXT_CONTAINS -> {
                service.findElementsByText(value)
            }
            SelectorStrategy.CLASS_NAME -> {
                service.findElementsByClassName(value)
            }
            else -> {
                Timber.w("Unsupported selector strategy: $strategy")
                emptyList()
            }
        }
    }

    /**
     * Set text on an element
     */
    suspend fun setElementText(element: AccessibilityNodeInfo, text: String): Boolean {
        return try {
            val service = accessibilityService ?: return false
            service.setNodeText(element, text)
        } catch (e: Exception) {
            Timber.e(e, "Failed to set element text")
            false
        }
    }
    
    /**
     * Click on an element
     */
    suspend fun clickElement(element: AccessibilityNodeInfo): Boolean {
        return try {
            val service = accessibilityService ?: return false
            val result = service.performClick(element)
            delay(config.captureDelay)
            result
        } catch (e: Exception) {
            Timber.e(e, "Failed to click element")
            false
        }
    }
    
    /**
     * Perform scroll action
     */
    suspend fun scroll(
        direction: ScrollDirection,
        @Suppress("UNUSED_PARAMETER")
        distance: Int = config.scrollDistance
    ): Boolean {
        return try {
            val service = accessibilityService ?: return false
            
            val forward = when (direction) {
                ScrollDirection.DOWN, ScrollDirection.RIGHT -> true
                ScrollDirection.UP, ScrollDirection.LEFT -> false
            }
            
            val result = service.performScroll(forward)
            delay(config.scrollTimeout)
            result
        } catch (e: Exception) {
            Timber.e(e, "Failed to scroll")
            false
        }
    }
    
    /**
     * Check if we can scroll more
     */
    fun hasScrollableContent(direction: ScrollDirection): Boolean {
        val service = accessibilityService ?: return false
        
        val forward = when (direction) {
            ScrollDirection.DOWN, ScrollDirection.RIGHT -> true
            ScrollDirection.UP, ScrollDirection.LEFT -> false
        }
        
        return service.canScrollMore(forward)
    }
    
    /**
     * Take a screenshot
     */
    fun takeScreenshot(filename: String): Boolean {
        // This would require MediaProjection API
        // Not implemented in this version
        Timber.w("Screenshot not implemented in AccessibilityService version")
        return false
    }
    
    /**
     * Get text from element
     */
    fun getElementText(element: AccessibilityNodeInfo): String {
        val service = accessibilityService ?: return ""
        return service.getNodeText(element)
    }
    
    /**
     * Wait for condition
     */
    suspend fun waitFor(
        condition: () -> Boolean,
        timeout: Long = config.waitTimeout,
        checkInterval: Long = 100L
    ): Boolean {
        val endTime = System.currentTimeMillis() + timeout
        while (System.currentTimeMillis() < endTime) {
            if (condition()) {
                return true
            }
            delay(checkInterval)
        }
        return false
    }
    
    /**
     * Wait for condition with retry logic
     * This is useful for waiting for UI elements that may take time to appear
     */
    suspend fun waitForWithRetry(
        condition: () -> Boolean,
        retryConfig: RetryUtils.RetryConfig = RetryUtils.Configs.FAST,
        waitTimeout: Long = config.waitTimeout
    ): Boolean {
        val result = RetryUtils.retryWithBackoff(retryConfig) { attemptNumber ->
            Timber.d("Waiting for condition, attempt $attemptNumber")
            waitFor(condition, waitTimeout)
        }
        
        return when (result) {
            is RetryUtils.RetryResult.Success -> result.value
            is RetryUtils.RetryResult.Failure -> {
                Timber.w("Condition not met after ${result.totalAttempts} attempts")
                false
            }
        }
    }
    
    /**
     * Press back button
     */
    fun pressBack() {
        accessibilityService?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
    }
    
    /**
     * Press home button
     */
    fun pressHome() {
        accessibilityService?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
    }
    
    /**
     * Check if accessibility service is enabled
     */
    fun isAccessibilityServiceEnabled(): Boolean {
        return accessibilityService != null
    }
    
    /**
     * Get the root node of the active window
     */
    fun getRootNode(): AccessibilityNodeInfo? {
        return accessibilityService?.rootInActiveWindow
    }
}
