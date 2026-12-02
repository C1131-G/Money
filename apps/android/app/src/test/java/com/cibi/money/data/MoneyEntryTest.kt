package com.cibi.money.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyEntryTest {
    @Test
    fun amountUsesExactMinorUnits() {
        assertEquals(12345L, parseAmountMinor("123.45"))
        assertEquals("₹123.45", formatAmountMinor(12345))
        assertNull(parseAmountMinor("0"))
        assertNull(parseAmountMinor("1.234"))
        assertNull(parseAmountMinor("999999999999999999999"))
        assertEquals(-120L, parseSignedAmountMinor("-1.20"))
        assertEquals("−₹1.20", formatAmountMinor(-120))
    }
}
