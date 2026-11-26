package com.fieldcapture.capture

import android.graphics.Bitmap
import com.fieldcapture.data.QualityCheck
import kotlin.math.abs

object CaptureQualityAnalyzer {
    const val MIN_MEAN_LUMINANCE = 45.0
    const val MIN_LAPLACIAN_VARIANCE = 90.0
    const val MIN_EDGE_COVERAGE = 0.012
    const val MAX_CLIPPED_PIXEL_SHARE = 0.5

    fun analyze(bitmap: Bitmap): QualityCheck {
        require(bitmap.width > 2 && bitmap.height > 2) { "Capture is too small to assess" }
        val width = minOf(bitmap.width, 240)
        val height = minOf(bitmap.height, 240)
        val sample = Bitmap.createScaledBitmap(bitmap, width, height, true)
        val pixels = IntArray(width * height)
        sample.getPixels(pixels, 0, width, 0, 0, width, height)
        if (sample !== bitmap) sample.recycle()
        val gray = DoubleArray(pixels.size)
        var luminance = 0.0
        var clippedPixelCount = 0
        pixels.forEachIndexed { index, color ->
            val value =
                0.2126 * ((color shr 16) and 0xff) +
                    0.7152 * ((color shr 8) and 0xff) +
                    0.0722 * (color and 0xff)
            gray[index] = value
            luminance += value
            if (value >= 250.0) clippedPixelCount++
        }

        val clippedPixelShare = clippedPixelCount.toDouble() / pixels.size
        var squaredLaplacian = 0.0
        var edgeCount = 0
        var centerEdgeCount = 0
        var sampleCount = 0
        val centerLeft = width / 4
        val centerRight = width * 3 / 4
        val centerTop = height / 4
        val centerBottom = height * 3 / 4
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val index = y * width + x
                val laplacian =
                    gray[index - 1] + gray[index + 1] + gray[index - width] +
                        gray[index + width] - 4.0 * gray[index]
                squaredLaplacian += laplacian * laplacian
                if (abs(laplacian) >= 24.0) {
                    edgeCount++
                    if (x in centerLeft..centerRight && y in centerTop..centerBottom) {
                        centerEdgeCount++
                    }
                }
                sampleCount++
            }
        }

        val mean = luminance / pixels.size
        val variance = squaredLaplacian / sampleCount
        val edgeCoverage = edgeCount.toDouble() / sampleCount
        val centerShare = if (edgeCount == 0) 0.0 else centerEdgeCount.toDouble() / edgeCount
        val flags = buildList {
            if (mean < MIN_MEAN_LUMINANCE) add("dark")
            if (clippedPixelShare > MAX_CLIPPED_PIXEL_SHARE) add("overexposed")
            if (variance < MIN_LAPLACIAN_VARIANCE) add("blurry")
            if (edgeCoverage < MIN_EDGE_COVERAGE || centerShare < 0.12) add("poorly_framed")
        }
        return QualityCheck(
            accepted = flags.isEmpty(),
            brightnessMean = mean,
            laplacianVariance = variance,
            edgeCoverage = edgeCoverage,
            centerEdgeShare = centerShare,
            flags = flags,
        )
    }
}
