package com.fieldcapture.domain

import com.fieldcapture.data.LineItemDraft

data class DamageSignal(
    val description: String,
    val evidenceId: String,
    val confidence: Double,
    val areaSqFt: Double? = null,
)

object LineItemCatalog {
    val codes = listOf(
        "WTR-MAP", "WTR-DRY", "WTR-CON", "WTR-REM", "WTR-DMO",
        "DRY-CUT", "DRY-RPL", "INS-RPL", "FLR-RMV", "FLR-RPL",
        "CAB-DET", "CLN-ANT",
    )

    fun draft(signal: DamageSignal): List<LineItemDraft> {
        val text = signal.description.lowercase()
        val code = when {
            "mold" in text || "mould" in text -> "CLN-ANT"
            "cabinet" in text && ("swell" in text || "soft" in text) -> "CAB-DET"
            "subfloor" in text || "floor" in text -> "FLR-RMV"
            "drywall" in text || "wall" in text || "ceiling" in text -> "DRY-CUT"
            "water" in text || "stain" in text || "leak" in text || "soft" in text -> "WTR-MAP"
            else -> "WTR-MAP"
        }
        val quantity = signal.areaSqFt?.takeIf { it > 0.0 } ?: 1.0
        val unit = if (signal.areaSqFt != null) "sq ft" else "EA"
        return listOf(
            LineItemDraft(
                code = code,
                description = description(code),
                quantity = quantity,
                unit = unit,
                confidence = signal.confidence.coerceIn(0.0, 1.0),
                evidenceIds = listOf(signal.evidenceId),
            ),
        )
    }

    fun description(code: String): String = when (code) {
        "WTR-MAP" -> "Moisture mapping and source investigation"
        "WTR-DRY" -> "Structural drying equipment, per day"
        "WTR-CON" -> "Containment setup, per room"
        "WTR-REM" -> "Water extraction, per hour"
        "WTR-DMO" -> "Selective water-damaged material removal, per sq ft"
        "DRY-CUT" -> "Remove damaged drywall, per sq ft"
        "DRY-RPL" -> "Replace and finish drywall, per sq ft"
        "INS-RPL" -> "Replace insulation, per sq ft"
        "FLR-RMV" -> "Remove damaged flooring or subfloor, per sq ft"
        "FLR-RPL" -> "Replace flooring or subfloor, per sq ft"
        "CAB-DET" -> "Detach and reset affected cabinet, per unit"
        "CLN-ANT" -> "Antimicrobial cleaning, per sq ft"
        else -> error("Unknown line-item code: $code")
    }
}
