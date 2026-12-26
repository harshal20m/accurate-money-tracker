package com.androidwalesir.accuratemoneytracker.domain

import java.math.BigDecimal

/** UPI, India's payments between people. The app only writes down whom to pay and how much; it never moves money. */
object Upi {
    const val CURRENCY = "INR"

    private val ID = Regex("[A-Za-z0-9][A-Za-z0-9._-]{1,254}@[A-Za-z][A-Za-z0-9]{1,63}")

    /** "asha@okbank": an e-mail address has a dot after the @, a UPI ID doesn't. */
    fun isId(text: String) = ID.matches(text)

    /** What a QR code holds, so that a UPI app opens with [id] and the amount filled in. */
    fun link(id: String, name: String, amountMinor: Long, note: String): String {
        require(isId(id) && amountMinor > 0)
        val parts = listOf("pa" to id, "pn" to name.trim().ifEmpty { id.substringBefore('@') }, "am" to BigDecimal.valueOf(amountMinor, 2).toPlainString(), "cu" to CURRENCY, "tn" to clean(note))
        return "upi://pay?" + parts.filter { it.second.isNotEmpty() }.joinToString("&") { (k, v) -> "$k=${encode(v)}" }
    }

    /** Banks turn down notes with signs in them, and long ones. */
    private fun clean(s: String) = s.filter { it.isLetterOrDigit() || it.category == CharCategory.NON_SPACING_MARK || it.category == CharCategory.COMBINING_SPACING_MARK || it == ' ' }.replace(Regex(" +"), " ").trim().take(40).trim()

    private fun encode(s: String): String = buildString {
        for (b in s.toByteArray(Charsets.UTF_8)) {
            val c = (b.toInt() and 0xff).toChar()
            if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._@") append(c) else append('%').append("%02X".format(java.util.Locale.ROOT, b.toInt() and 0xff))
        }
    }
}
