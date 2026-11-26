package com.fieldcapture.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceCommandParserTest {
    @Test
    fun parsesRequiredCommands() {
        assertEquals(VoiceCommand.Nameplate, VoiceCommandParser.parse("capture nameplate"))
        assertEquals(
            VoiceCommand.Damage("Kitchen", "North Wall"),
            VoiceCommandParser.parse("capture damage kitchen, north wall"),
        )
        assertEquals(
            VoiceCommand.Damage("Kitchen", "North Wall"),
            VoiceCommandParser.parse("capture damage kitchen north wall"),
        )
        assertEquals(
            VoiceCommand.Note("subfloor soft by the cabinet"),
            VoiceCommandParser.parse("note: subfloor soft by the cabinet"),
        )
        assertEquals(VoiceCommand.Retake, VoiceCommandParser.parse("retake"))
    }

    @Test
    fun parsesLivingRoomFloorAndNormalizesLabels() {
        assertEquals(
            VoiceCommand.Damage("Living Room", "Floor"),
            VoiceCommandParser.parse("capture damage living room floor"),
        )
    }

    @Test
    fun refusesAmbiguousOrEmptyCommands() {
        assertEquals(VoiceCommand.Unrecognized, VoiceCommandParser.parse("note:"))
        assertEquals(VoiceCommand.Unrecognized, VoiceCommandParser.parse("capture damage kitchen somewhere"))
    }

    @Test
    fun distinguishesEmptyInputAndDamageMissingDetails() {
        assertEquals(VoiceCommand.Empty, VoiceCommandParser.parse(""))
        assertEquals(VoiceCommand.Empty, VoiceCommandParser.parse("   "))
        assertEquals(
            VoiceCommand.DamageNeedsDetails(listOf("room", "surface")),
            VoiceCommandParser.parse("capture damage"),
        )
    }
}
