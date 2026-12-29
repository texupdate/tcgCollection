package com.texupdate.tcgcollection.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ManualValuesUiTest {
    @Test
    fun blankIsMissingAndZeroIsKnown() {
        assertNull(parseValue("  "))
        assertEquals("0.00", parseValue("0"))
        assertEquals("0.00", parseValue("0,00"))
    }

    @Test
    fun valuesRoundHalfUpAndAcceptBrazilianDecimalSeparator() {
        assertEquals("3.56", parseValue("3,555"))
        assertEquals("4.76", parseValue("4.755"))
        assertEquals("999999999.99", parseValue("999999999,99"))
    }

    @Test
    fun rejectsInvalidOrOutOfRangeValues() {
        listOf("-1", "abc", "1.2.3", "1000000000", "999999999,991").forEach { input ->
            assertThrows(IllegalArgumentException::class.java) { parseValue(input) }
        }
    }
}
