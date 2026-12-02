package com.newstar.live

import org.junit.Assert.assertEquals
import org.junit.Test

class NativeCurrencyAmountFormatterTest {
    @Test
    fun formatsTwoDigitCurrencyFromMinorUnits() {
        assertEquals("USD 10.50", formatNativeMinorAmount(1050L, "USD"))
        assertEquals("USD 10.50", formatNativeMinorAmount(1050L, " usd "))
    }

    @Test
    fun formatsZeroDigitCurrencyWithoutDecimalPlaces() {
        assertEquals("JPY 1050", formatNativeMinorAmount(1050L, "JPY"))
    }

    @Test
    fun formatsThreeDigitCurrencyCorrectly() {
        assertEquals("KWD 1.050", formatNativeMinorAmount(1050L, "KWD"))
    }

    @Test
    fun doesNotAssumeUsdForMissingOrInvalidCurrency() {
        assertEquals(
            "Currency unavailable · 1050 minor units",
            formatNativeMinorAmount(1050L, "")
        )
        assertEquals(
            "Currency unavailable · 1050 minor units",
            formatNativeMinorAmount(1050L, "NOT_A_CURRENCY")
        )
        assertEquals(
            "Currency unavailable · 1050 minor units",
            formatNativeMinorAmount(1050L, "XXX")
        )
    }

    @Test
    fun preservesNegativeAmountsForReversalHistory() {
        assertEquals("USD -1.25", formatNativeMinorAmount(-125L, "USD"))
    }
}
