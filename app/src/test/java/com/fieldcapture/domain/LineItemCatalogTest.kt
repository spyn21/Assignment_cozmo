package com.fieldcapture.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineItemCatalogTest {
    @Test
    fun definesTwelveStableCodes() {
        assertEquals(12, LineItemCatalog.codes.size)
        assertEquals(LineItemCatalog.codes.size, LineItemCatalog.codes.toSet().size)
    }

    @Test
    fun unknownDamageDraftsInvestigationNotDemolition() {
        val item = LineItemCatalog.draft(
            DamageSignal("unclassified", "evidence-1", confidence = 0.2),
        ).single()
        assertEquals("WTR-MAP", item.code)
        assertEquals("EA", item.unit)
        assertTrue(item.requiresReview)
    }

    @Test
    fun explicitSubfloorNoteCreatesReviewableRemovalDraft() {
        val item = LineItemCatalog.draft(
            DamageSignal("soft subfloor by cabinet", "evidence-2", confidence = 0.68, areaSqFt = 6.0),
        ).single()
        assertEquals("FLR-RMV", item.code)
        assertEquals("sq ft", item.unit)
        assertEquals(6.0, item.quantity, 0.0)
    }
}
