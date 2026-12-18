package com.androidwalesir.accuratemoneytracker.detection

import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType

/**
 * Exact formats of a few banks' alerts, tried before the generic fallback. Templates use named groups:
 * `amt` (required), `cur`, `acct`, `mer`. Add a bank by adding a [BankRule] and fixtures in MessageParserTest.
 * [senders] matches SMS sender ids ("VM-HDFCBK") and app package names.
 */
data class BankRule(
    val id: String,
    val senders: Regex,
    /** Currency for templates without a currency token. */
    val currency: String?,
    val templates: List<Template>,
) {
    data class Template(val type: TransactionType, val regex: Regex)
}

object BankRules {
    private const val AMT = "(?<amt>[0-9][0-9,]*(?:\\.[0-9]{1,2})?)"
    private const val INR = "(?<cur>rs\\.?|inr|₹)\\s?"
    private const val MASK = "[x*.]*"

    private fun t(type: TransactionType, pattern: String) = BankRule.Template(type, Regex(pattern, RegexOption.IGNORE_CASE))
    private val E = TransactionType.EXPENSE
    private val I = TransactionType.INCOME

    val all = listOf(
        BankRule(
            "hdfc", Regex("(?i)hdfc"), "INR",
            listOf(
                t(E, "spent $INR$AMT from hdfc bank card $MASK(?<acct>\\d{4}) at (?<mer>.+?) on "),
                t(E, "sent $INR$AMT from hdfc bank a/c $MASK(?<acct>\\d{3,4}) to (?<mer>.+?) on "),
                t(I, "$INR$AMT credited to hdfc bank a/c $MASK(?<acct>\\d{3,4}) on \\S+ from (?:vpa )?(?<mer>\\S+)"),
            ),
        ),
        BankRule(
            "icici", Regex("(?i)icici"), "INR",
            listOf(
                t(E, "acct $MASK(?<acct>\\d{3,4}) debited (?:for|with) $INR$AMT on \\S+;?\\s*(?<mer>.+?) credited"),
                t(E, "$INR$AMT spent (?:using|on) icici bank card $MASK(?<acct>\\d{4}) on \\S+ (?:on|at) (?<mer>.+?)\\.(?:\\s|$)"),
                t(I, "acct $MASK(?<acct>\\d{3,4}) is credited with $INR$AMT on \\S+ from (?<mer>.+?)\\."),
            ),
        ),
        BankRule(
            "sbi", Regex("(?i)sbi(inb|upi|psg|bnk)?|atmsbi|cbssbi|com\\.sbi"), "INR",
            listOf(
                t(E, "a/c $MASK(?<acct>\\d{4}) debited by $AMT on date \\S+ trf to (?<mer>.+?) ref ?no"),
                t(I, "a/c $MASK(?<acct>\\d{4})-credited by $INR$AMT on \\S+ transfer from (?<mer>.+?) ref ?no"),
            ),
        ),
        BankRule(
            "axis", Regex("(?i)axis"), "INR",
            listOf(
                t(E, "$INR$AMT debited from a/c no\\. $MASK(?<acct>\\d{4}) on .+? info-? ?upi/p2[am]/\\d+/(?<mer>[^./]+)"),
                t(E, "$INR$AMT spent on (?:axis bank )?card no\\. $MASK(?<acct>\\d{4}) at (?<mer>.+?) on "),
                t(I, "$INR$AMT credited to a/c no\\. $MASK(?<acct>\\d{4}) on .+? info-? ?(?:upi/p2[am]/\\d+/|neft/[^/]+/)(?<mer>[^./]+)"),
            ),
        ),
        BankRule(
            "kotak", Regex("(?i)kotak"), "INR",
            listOf(
                t(E, "sent $INR$AMT from kotak bank ac $MASK(?<acct>\\d{4}) to (?<mer>\\S+) on "),
                t(I, "received $INR$AMT in your kotak bank ac $MASK(?<acct>\\d{4}) from (?<mer>\\S+) on "),
            ),
        ),
        BankRule(
            "chase", Regex("(?i)chase"), "USD",
            listOf(
                t(E, "you made an? (?<cur>\\$)$AMT transaction with (?<mer>.+?) on .+?ending in (?<acct>\\d{4})"),
                t(I, "you received an? (?<cur>\\$)$AMT (?:direct deposit|zelle® payment|zelle payment|payment) from (?<mer>.+?) (?:to|in|into) your .*?ending in (?<acct>\\d{4})"),
            ),
        ),
        BankRule(
            "amex", Regex("(?i)amex|americanexpress"), "USD",
            listOf(
                t(E, "a charge of (?<cur>\\$)$AMT at (?<mer>.+?) was made on your .*?card ending in (?<acct>\\d{4,5})"),
            ),
        ),
    )

    fun forSender(sender: String?): BankRule? = sender?.let { s -> all.firstOrNull { it.senders.containsMatchIn(s) } }
}
