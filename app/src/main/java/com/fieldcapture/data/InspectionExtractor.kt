package com.fieldcapture.data

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

class InspectionExtractor {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun readNameplate(bitmap: Bitmap): NameplateFields {
        val result = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
        val lines = result.textBlocks.flatMap { it.lines }
        val text = lines.joinToString("\n") { it.text }
        fun field(label: Regex, valuePattern: Regex): ConfidenceValue {
            val match = label.find(text)
            if (match != null) {
                val candidate = text.substring(match.range.last + 1).lineSequence().firstOrNull().orEmpty()
                    .replace(Regex("^[\\s:#-]+"), "")
                    .takeIf(String::isNotBlank)
                if (candidate != null) return ConfidenceValue(candidate, 0.72, "on_device_ocr_label")
            }
            val candidate = valuePattern.find(text)?.value
            return if (candidate != null) ConfidenceValue(candidate, 0.42, "on_device_ocr_pattern")
            else ConfidenceValue()
        }
        val averageLineConfidence = lines.mapNotNull { it.confidence }.average()
            .takeIf(Double::isFinite)?.coerceIn(0.0, 1.0) ?: 0.5
        fun adjust(value: ConfidenceValue): ConfidenceValue {
            val confidence = value.confidence ?: return value
            return value.copy(confidence = minOf(confidence, averageLineConfidence))
        }

        return NameplateFields(
            make = adjust(field(Regex("(?i)\\b(make|manufacturer|brand)\\b\\s*[:#-]?"), Regex("(?i)\\b(?:GE|Whirlpool|Samsung|LG|Bosch|Maytag|Frigidaire|Rheem|AO Smith|Bradford White)\\b"))),
            model = adjust(field(Regex("(?i)\\bmodel\\b\\s*[:#-]?"), Regex("(?i)\\bmodel\\s*(?:no\\.?|number)?\\s*[:#-]?\\s*[A-Z0-9][A-Z0-9-]{3,}\\b"))),
            serialNumber = adjust(field(Regex("(?i)\\b(serial|s/n|serial number)\\b\\s*[:#-]?"), Regex("(?i)\\b(?:serial|s/n)\\s*[:#-]?\\s*[A-Z0-9-]{5,}\\b"))),
            manufactureDate = adjust(field(Regex("(?i)\\b(date|manufactured|mfg)\\b\\s*[:#-]?"), Regex("\\b(?:19|20)\\d{2}[-/]\\d{1,2}(?:[-/]\\d{1,2})?\\b"))),
        )
    }

    fun close() {
        recognizer.close()
    }
}
