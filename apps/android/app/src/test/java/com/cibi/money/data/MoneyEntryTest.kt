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

    @Test
    fun rupeesAreGroupedTheIndianWay() {
        assertEquals("₹0", formatAmountMinor(0))
        assertEquals("₹950", formatAmountMinor(95_000))
        assertEquals("₹1,000", formatAmountMinor(100_000))
        assertEquals("₹2,50,000", formatAmountMinor(25_000_000))
        assertEquals("₹1,23,45,678.90", formatAmountMinor(1_234_567_890))
        assertEquals("−₹12,500.05", formatAmountMinor(-1_250_005))
    }
}
