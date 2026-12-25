package com.androidwalesir.accuratemoneytracker.domain

/** What somebody types into the search field. */
object SearchText {
    /** The amounts of [range] have this many decimals, enough for every currency. */
    const val DECIMALS = 4

    /** Every word has to be found somewhere, so "raj dinner" finds the dinner Raj owes for. */
    fun words(text: String): List<String> = text.split(' ', '\u00A0', '\n').filter { it.isNotBlank() }

    /**
     * The amounts a word stands for, or null if it's no amount: "250" means 250.00 to 250.99, "250.5" means 250.50
     * to 250.59, "1,00,000" and "₹250" work too. [decimal] is the region's decimal sign.
     */
    fun range(word: String, decimal: Char): LongRange? {
        val t = word.trim { it.category == CharCategory.CURRENCY_SYMBOL }
        if (t.none(Char::isDigit) || t.any { !it.isDigit() && it !in ".,'" }) return null
        val whole = t.substringBefore(decimal).filter(Char::isDigit)
        val fraction = if (decimal in t) t.substringAfter(decimal) else ""
        if (whole.length > 13 || fraction.length > DECIMALS || !fraction.all(Char::isDigit)) return null
        val from = (whole + fraction.padEnd(DECIMALS, '0')).toLong()
        return from until from + (1..DECIMALS - fraction.length).fold(1L) { step, _ -> step * 10 }
    }
}
