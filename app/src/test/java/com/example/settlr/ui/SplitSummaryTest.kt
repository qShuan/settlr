package com.example.settlr.ui

import com.example.settlr.data.model.SplitMethod
import com.example.settlr.ui.screens.splitSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class SplitSummaryTest {

    @Test
    fun splitSummary_namesMethodAndUsesPolishPlural() {
        assertEquals("Równo na 1 osobę", splitSummary(SplitMethod.EQUAL, 1))
        assertEquals("Równo na 2 osoby", splitSummary(SplitMethod.EQUAL, 2))
        assertEquals("Procentowo na 5 osób", splitSummary(SplitMethod.PERCENT, 5))
        assertEquals("Wagami na 12 osób", splitSummary(SplitMethod.SHARES, 12))
        assertEquals("Kwotami na 22 osoby", splitSummary(SplitMethod.EXACT, 22))
    }
}
