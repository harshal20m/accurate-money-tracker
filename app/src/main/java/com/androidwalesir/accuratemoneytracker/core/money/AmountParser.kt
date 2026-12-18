package com.androidwalesir.accuratemoneytracker.core.money

/**
 * Parses what a user types into an amount field. Accepts "." or "," as the decimal separator
 * (the last one wins when both appear and grouping is used), ignores spaces and grouping marks,
 * and rejects more fraction digits than the currency allows.
 */
object AmountParser {

    sealed interface Result {
        data class Ok(val money: Money) : Result
        data object Empty : Result
        data object Invalid : Result
        data class TooManyDecimals(val allowed: Int) : Result
    }

    fun parse(input: String, currency: CurrencyCode, decimalSeparator: Char = '.'): Result {
        var s = input.trim().replace(" ", "").replace("\u00A0", "").replace("\u202F", "").replace("'", "")
        if (s.isEmpty()) return Result.Empty
        val negative = s.startsWith("-") || s.startsWith("\u2212")
        if (negative) s = s.substring(1)
        if (s.isEmpty()) return Result.Invalid

        val groupSeparator = if (decimalSeparator == ',') '.' else ','
        val hasDecimal = s.count { it == decimalSeparator }
        val normalized = when {
            hasDecimal > 1 -> return Result.Invalid
            // "12,50" typed with a '.' locale but no '.' present: treat a lone trailing ",dd" as decimal
            hasDecimal == 0 && s.count { it == groupSeparator } == 1 &&
                s.substringAfter(groupSeparator).length in 1..currency.minorUnits.coerceAtLeast(0) &&
                s.substringAfter(groupSeparator).length != 3 ->
                s.replace(groupSeparator, '.')
            else -> s.replace(groupSeparator.toString(), "").replace(decimalSeparator, '.')
        }
        if (!normalized.matches(Regex("""\d*(\.\d*)?""")) || normalized.none(Char::isDigit)) return Result.Invalid
        val fraction = normalized.substringAfter('.', "")
        if (fraction.length > currency.minorUnits) return Result.TooManyDecimals(currency.minorUnits)
        val value = normalized.removeSuffix(".").ifEmpty { "0" }.let { if (it.startsWith(".")) "0$it" else it }
            .toBigDecimalOrNull() ?: return Result.Invalid
        return try {
            Result.Ok(Money.ofMajor(if (negative) value.negate() else value, currency))
        } catch (_: ArithmeticException) {
            Result.Invalid
        }
    }
}
