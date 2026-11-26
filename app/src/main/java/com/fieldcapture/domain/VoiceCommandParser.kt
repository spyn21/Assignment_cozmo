package com.fieldcapture.domain

import java.util.Locale

sealed interface VoiceCommand {
    data object Nameplate : VoiceCommand
    data class Damage(val room: String, val surface: String) : VoiceCommand
    data class DamageNeedsDetails(val missingFields: List<String>) : VoiceCommand
    data class Note(val text: String) : VoiceCommand
    data object Retake : VoiceCommand
    data object Empty : VoiceCommand
    data object Unrecognized : VoiceCommand
}

object VoiceCommandParser {
    private val damagePrefix = Regex("^capture\\s+damage\\s+(.+)$", RegexOption.IGNORE_CASE)
    private val knownSurfaces =
        listOf(
            "north wall", "south wall", "east wall", "west wall",
            "wall", "ceiling", "floor", "subfloor", "cabinet", "baseboard",
        )

    fun parse(utterance: String): VoiceCommand {
        val text = utterance.trim().replace(Regex("\\s+"), " ")
        if (text.isEmpty()) return VoiceCommand.Empty
        if (text.equals("capture nameplate", ignoreCase = true)) return VoiceCommand.Nameplate
        if (text.equals("capture damage", ignoreCase = true)) {
            return VoiceCommand.DamageNeedsDetails(listOf("room", "surface"))
        }
        if (text.equals("retake", ignoreCase = true) || text.equals("capture again", ignoreCase = true)) {
            return VoiceCommand.Retake
        }
        if (text.startsWith("note:", ignoreCase = true)) {
            return text.substringAfter(':').trim().takeIf(String::isNotEmpty)
                ?.let(VoiceCommand::Note) ?: VoiceCommand.Unrecognized
        }

        val remainder = damagePrefix.matchEntire(text)?.groupValues?.get(1) ?: return VoiceCommand.Unrecognized
        val parts = remainder.split(',').map(String::trim).filter(String::isNotEmpty)
        if (parts.size == 2) {
            return VoiceCommand.Damage(displayLabel(parts[0]), displayLabel(parts[1]))
        }
        val normalized = remainder.lowercase()
        val surface = knownSurfaces.firstOrNull { normalized.endsWith(it) } ?: return VoiceCommand.Unrecognized
        val room = remainder.dropLast(surface.length).trim().trimEnd(',', ';')
        return if (room.isNotBlank()) {
            VoiceCommand.Damage(displayLabel(room), displayLabel(surface))
        } else {
            VoiceCommand.Unrecognized
        }
    }

    private fun displayLabel(value: String): String =
        value.split(Regex("\\s+")).joinToString(" ") { word ->
            word.replaceFirstChar { character -> character.toString().uppercase(Locale.ROOT) }
        }
}
