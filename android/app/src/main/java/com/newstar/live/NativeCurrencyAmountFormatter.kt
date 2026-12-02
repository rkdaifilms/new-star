package com.newstar.live

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Currency
import java.util.Locale

/**
 * Formats a server-provided amount in ISO 4217 minor units.
 * Unknown currencies remain explicitly unformatted; USD is never assumed.
 */
internal fun formatNativeMinorAmount(amountMinor: Long, currencyCode: String): String {
    val currency = runCatching {
        Currency.getInstance(currencyCode.trim().uppercase(Locale.ROOT))
    }.getOrNull()

    if (currency == null || currency.defaultFractionDigits < 0) {
        return "Currency unavailable · $amountMinor minor units"
    }

    val amount = BigDecimal.valueOf(amountMinor, currency.defaultFractionDigits)
        .setScale(currency.defaultFractionDigits, RoundingMode.HALF_UP)
        .toPlainString()
    return "${currency.currencyCode} $amount"
}
