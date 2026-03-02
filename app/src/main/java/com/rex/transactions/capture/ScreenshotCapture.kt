@file:Suppress("NewApi")
package com.rex.transactions.capture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.ScreenshotResult
import android.graphics.Bitmap
import android.os.Build
import com.rex.transactions.automation.service.AutomationAccessibilityService
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import timber.log.Timber
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class ScreenshotCapture @Inject constructor() {

    private val executor: Executor = Executors.newSingleThreadExecutor()

    suspend fun capture(): Bitmap? {
        val service = AutomationAccessibilityService.getInstance()
        if (service == null) {
            Timber.e("AccessibilityService not available for screenshot")
            return null
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Timber.e("takeScreenshot requires API 30+, current: ${Build.VERSION.SDK_INT}")
            return null
        }

        return try {
            withTimeout(5000L) {
                suspendCancellableCoroutine { continuation ->
                    service.takeScreenshot(
                        0,
                        executor,
                        object : AccessibilityService.TakeScreenshotCallback() {
                            override fun onSuccess(result: ScreenshotResult) {
                                val bitmap = Bitmap.wrapHardwareBuffer(
                                    result.hardwareBuffer,
                                    result.colorSpace
                                )
                                result.hardwareBuffer.close()
                                if (bitmap != null) {
                                    val softBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, false)
                                    bitmap.recycle()
                                    continuation.resume(softBitmap)
                                } else {
                                    continuation.resume(null)
                                }
                            }

                            override fun onFailure(errorCode: Int) {
                                Timber.e("Screenshot failed with error code: $errorCode")
                                continuation.resume(null)
                            }
                        }
                    )
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Screenshot capture failed")
            null
        }
    }
}
