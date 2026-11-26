package com.fieldcapture.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ConfidenceValueTest {
    @Test
    fun unobservedFieldHasNoValueOrConfidence() {
        val field = ConfidenceValue()
        assertEquals(null, field.value)
        assertEquals(null, field.confidence)
        assertEquals("not_observed", field.source)
    }

    @Test
    fun observedConfidenceMustBeWithinZeroAndOne() {
        assertEquals(0.0, checkNotNull(ConfidenceValue("value", 0.0).confidence), 0.0)
        assertEquals(1.0, checkNotNull(ConfidenceValue("value", 1.0).confidence), 0.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsConfidenceOutsideValidRange() {
        ConfidenceValue("value", 1.01)
    }
}
