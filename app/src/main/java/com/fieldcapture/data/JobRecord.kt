package com.fieldcapture.data

import kotlinx.serialization.Serializable

@Serializable
data class ConfidenceValue(
    val value: String? = null,
    val confidence: Double? = null,
    val source: String = "not_observed",
) {
    init {
        require(confidence == null || confidence in 0.0..1.0)
    }
}

@Serializable
data class QualityCheck(
    val accepted: Boolean,
    val brightnessMean: Double,
    val laplacianVariance: Double,
    val edgeCoverage: Double,
    val centerEdgeShare: Double,
    val flags: List<String>,
)

@Serializable
data class Evidence(
    val id: String,
    val fileName: String,
    val mimeType: String = "image/jpeg",
    val sha256: String,
    val capturedAt: String,
    val quality: QualityCheck,
)

@Serializable
data class NameplateFields(
    val make: ConfidenceValue = ConfidenceValue(),
    val model: ConfidenceValue = ConfidenceValue(),
    val serialNumber: ConfidenceValue = ConfidenceValue(),
    val manufactureDate: ConfidenceValue = ConfidenceValue(),
)

@Serializable
data class DamageFields(
    val room: ConfidenceValue = ConfidenceValue(),
    val surface: ConfidenceValue = ConfidenceValue(),
    val damageType: ConfidenceValue = ConfidenceValue(),
    val roughSizeSqFt: ConfidenceValue = ConfidenceValue(),
    val visibleAreaPercent: ConfidenceValue = ConfidenceValue(),
)

@Serializable
data class StructuredNote(
    val text: String,
    val room: ConfidenceValue = ConfidenceValue(),
    val surface: ConfidenceValue = ConfidenceValue(),
    val observation: ConfidenceValue = ConfidenceValue(),
    val action: ConfidenceValue = ConfidenceValue(),
)

@Serializable
data class LineItemDraft(
    val code: String,
    val description: String,
    val quantity: Double,
    val unit: String,
    val confidence: Double,
    val evidenceIds: List<String> = emptyList(),
    val requiresReview: Boolean = true,
)

@Serializable
data class Observation(
    val id: String,
    val kind: String,
    val createdAt: String,
    val evidenceId: String? = null,
    val nameplate: NameplateFields? = null,
    val damage: DamageFields? = null,
    val note: StructuredNote? = null,
)

@Serializable
data class JobRecord(
    val schemaVersion: Int = 1,
    val jobId: String,
    val createdAt: String,
    val status: String = "draft",
    val observations: List<Observation> = emptyList(),
    val evidence: List<Evidence> = emptyList(),
    val draftLineItems: List<LineItemDraft> = emptyList(),
)
