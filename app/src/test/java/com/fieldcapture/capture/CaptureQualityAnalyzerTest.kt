package com.fieldcapture.capture

import android.graphics.Bitmap
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CaptureQualityAnalyzerTest {
    @Test
    fun darkFlatFrameIsRejectedForRetake() {
        val bitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.rgb(10, 10, 10))
        val result = CaptureQualityAnalyzer.analyze(bitmap)
        assertFalse(result.accepted)
        assertTrue(result.flags.contains("dark"))
        assertTrue(result.flags.contains("blurry"))
        bitmap.recycle()
    }

    @Test
    fun highContrastCenteredFramePassesProvisionalChecks() {
        val bitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(120 * 120)
        for (y in 0 until 120) {
            for (x in 0 until 120) {
                pixels[y * 120 + x] = if ((x / 3 + y / 3) % 2 == 0) {
                    android.graphics.Color.WHITE
                } else {
                    android.graphics.Color.BLACK
                }
            }
        }
        bitmap.setPixels(pixels, 0, 120, 0, 0, 120, 120)
        val result = CaptureQualityAnalyzer.analyze(bitmap)
        assertTrue(result.accepted)
        bitmap.recycle()
    }

    @Test
    fun clippedHighlightsRequireRetakeForOverexposure() {
        val bitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.WHITE)
        val result = CaptureQualityAnalyzer.analyze(bitmap)
        assertFalse(result.accepted)
        assertTrue(result.flags.contains("overexposed"))
        bitmap.recycle()
    }

    @Test
    fun smallCenteredSubjectIsFlaggedAsPoorlyFramed() {
        val bitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.rgb(180, 180, 180))
        val pixels = IntArray(30 * 30) { android.graphics.Color.BLACK }
        bitmap.setPixels(pixels, 0, 30, 45, 45, 30, 30)
        val result = CaptureQualityAnalyzer.analyze(bitmap)
        assertFalse(result.accepted)
        assertTrue(result.flags.contains("poorly_framed"))
        bitmap.recycle()
    }
}
