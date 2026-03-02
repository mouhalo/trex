@file:Suppress("NewApi")
package com.rex.transactions.capture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.ScreenshotResult
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.rex.transactions.automation.service.AutomationAccessibilityService
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import timber.log.Timber
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class ScreenshotCapture @Inject constructor() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = Executor { command -> mainHandler.post(command) }

    suspend fun capture(): Bitmap? {
        val service = AutomationAccessibilityService.getInstance()
        if (service == null) {
            Timber.e("ScreenshotCapture: AccessibilityService not available")
            return null
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Timber.e("ScreenshotCapture: requires API 30+, current: ${Build.VERSION.SDK_INT}")
            return null
        }

        return try {
            Timber.d("ScreenshotCapture: taking screenshot...")
            withTimeout(10000L) {
                suspendCancellableCoroutine { continuation ->
                    try {
                        service.takeScreenshot(
                            0,
                            mainExecutor,
                            object : AccessibilityService.TakeScreenshotCallback {
                                override fun onSuccess(result: ScreenshotResult) {
                                    Timber.d("ScreenshotCapture: onSuccess called")
                                    try {
                                        val bitmap = Bitmap.wrapHardwareBuffer(
                                            result.hardwareBuffer,
                                            result.colorSpace
                                        )
                                        result.hardwareBuffer.close()
                                        if (bitmap != null) {
                                            val softBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, false)
                                            bitmap.recycle()
                                            Timber.d("ScreenshotCapture: bitmap created ${softBitmap.width}x${softBitmap.height}")
                                            continuation.resume(softBitmap)
                                        } else {
                                            Timber.e("ScreenshotCapture: wrapHardwareBuffer returned null")
                                            continuation.resume(null)
                                        }
                                    } catch (e: Exception) {
                                        Timber.e(e, "ScreenshotCapture: error processing screenshot result")
                                        continuation.resume(null)
                                    }
                                }

                                override fun onFailure(errorCode: Int) {
                                    val errorMsg = when (errorCode) {
                                        AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT ->
                                            "interval too short (wait 1s between screenshots)"
                                        AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR ->
                                            "internal error"
                                        else -> "unknown error code: $errorCode"
                                    }
                                    Timber.e("ScreenshotCapture: FAILED - $errorMsg")
                                    continuation.resume(null)
                                }
                            }
                        )
                    } catch (e: Exception) {
                        Timber.e(e, "ScreenshotCapture: takeScreenshot threw exception")
                        continuation.resume(null)
                    }
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "ScreenshotCapture: timeout or coroutine error")
            null
        }
    }
}
