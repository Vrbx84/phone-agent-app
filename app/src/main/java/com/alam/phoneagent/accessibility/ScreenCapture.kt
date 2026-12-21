package com.alam.phoneagent.accessibility

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.util.Base64
import android.view.Display
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

/**
 * Android 11+ (API 30+) no-root screenshot capture with optional
 * Set-of-Mark (SoM) numbered bounding boxes over interactive nodes.
 */
object ScreenCapture {

    suspend fun captureBase64Jpeg(
        service: AccessibilityService,
        nodes: List<UiNodeItem>,
        drawSetOfMark: Boolean = true,
        maxWidthPx: Int = 720
    ): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null

        val rawBitmap = takeScreenshotCompat(service) ?: return null
        val softBitmap = try {
            rawBitmap.copy(Bitmap.Config.ARGB_8888, true)
        } finally {
            rawBitmap.recycle()
        } ?: return null

        val scaledBitmap = try {
            val scale = if (softBitmap.width > maxWidthPx) {
                maxWidthPx.toFloat() / softBitmap.width.toFloat()
            } else {
                1f
            }
            if (drawSetOfMark && nodes.isNotEmpty()) {
                drawMarks(softBitmap, nodes)
            }
            if (scale < 1f) {
                val targetH = (softBitmap.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(softBitmap, maxWidthPx, targetH, true).also {
                    softBitmap.recycle()
                }
            } else {
                softBitmap
            }
        } catch (e: Exception) {
            softBitmap.recycle()
            return null
        }

        return try {
            val out = ByteArrayOutputStream()
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 72, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } finally {
            scaledBitmap.recycle()
        }
    }

    private fun drawMarks(bitmap: Bitmap, nodes: List<UiNodeItem>) {
        val canvas = Canvas(bitmap)
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.argb(210, 59, 130, 246)
        }
        val tagBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(230, 30, 64, 175)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 26f
            isFakeBoldText = true
        }

        for (item in nodes) {
            if (!item.clickable && !item.editable && !item.scrollable) continue
            val r = item.bounds
            val rectF = RectF(
                r.left.toFloat().coerceIn(0f, bitmap.width.toFloat()),
                r.top.toFloat().coerceIn(0f, bitmap.height.toFloat()),
                r.right.toFloat().coerceIn(0f, bitmap.width.toFloat()),
                r.bottom.toFloat().coerceIn(0f, bitmap.height.toFloat())
            )
            if (rectF.width() < 12f || rectF.height() < 12f) continue
            canvas.drawRect(rectF, boxPaint)

            val label = "${item.id}"
            val tw = textPaint.measureText(label)
            val tagRect = RectF(rectF.left, rectF.top, rectF.left + tw + 14f, rectF.top + 32f)
            canvas.drawRoundRect(tagRect, 6f, 6f, tagBgPaint)
            canvas.drawText(label, tagRect.left + 7f, tagRect.bottom - 7f, textPaint)
        }
    }

    private suspend fun takeScreenshotCompat(service: AccessibilityService): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return suspendCancellableCoroutine { cont ->
            service.takeScreenshot(
                Display.DEFAULT_DISPLAY,
                service.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                        val buffer = screenshot.hardwareBuffer
                        val colorSpace = screenshot.colorSpace
                        val bitmap = try {
                            Bitmap.wrapHardwareBuffer(buffer, colorSpace)
                        } catch (_: Exception) {
                            null
                        } finally {
                            buffer.close()
                        }
                        if (cont.isActive) cont.resume(bitmap)
                    }

                    override fun onFailure(errorCode: Int) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            )
        }
    }
}
