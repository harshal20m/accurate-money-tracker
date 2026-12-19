package com.androidwalesir.accuratemoneytracker.detection

import com.androidwalesir.accuratemoneytracker.core.locale.RegionDefaults
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import java.math.BigDecimal
import java.security.MessageDigest

/** What a bank message says happened. Amount is positive; [type] says which way it went. */
data class ParsedMessage(
    val type: TransactionType,
    val amount: Money,
    /** Last digits of the account or card, when the message names one. */
    val last4: String?,
    val merchant: String?,
    /** One of the [RegionDefaults] payment-mode constants, when the text makes it clear. */
    val paymentMode: String?,
    /** Cash taken out at an ATM: really a move to the cash wallet, not spending. */
    val atmWithdrawal: Boolean,
    /** Id of the bank rule that matched, or null for the generic fallback. */
    val bankId: String?,
    /** 0–100: how sure the parser is. Bank templates score highest. */
    val confidence: Int,
    /** The 12-digit UPI/IMPS reference: the same in every message about one payment. */
    val refNo: String? = null,
)

/** Why a message was skipped, for tests and debugging (nothing is stored). */
enum class SkipReason { NOT_FINANCIAL, OTP, PROMOTION, FAILED, PENDING_OR_REMINDER, NO_AMOUNT, NO_DIRECTION }

sealed interface ParseResult {
    data class Transaction(val parsed: ParsedMessage) : ParseResult
    data class Skipped(val reason: SkipReason) : ParseResult
}

/**
 * Turns a bank SMS or app notification into a [ParsedMessage]. Pure Kotlin, no Android, no network.
 * Order: drop OTPs, promotions, failed and future/reminder messages; try the sender's bank templates;
 * then a generic fallback (amount + direction words + account digits + merchant).
 * The user confirms every result, so the fallback leans towards finding something.
 */
object MessageParser {

    fun parse(text: String, sender: String? = null, defaultCurrency: CurrencyCode? = null): ParseResult {
        val t = normalize(text)
        val lower = t.lowercase()
        if (OTP.containsMatchIn(lower)) return ParseResult.Skipped(SkipReason.OTP)
        if (FAILED.containsMatchIn(lower)) return ParseResult.Skipped(SkipReason.FAILED)
        if (PENDING.containsMatchIn(lower)) return ParseResult.Skipped(SkipReason.PENDING_OR_REMINDER)
        val verb = direction(lower)
        if (verb == null && PROMO.containsMatchIn(lower)) return ParseResult.Skipped(SkipReason.PROMOTION)
        if (verb != null && PROMO_STRONG.containsMatchIn(lower)) return ParseResult.Skipped(SkipReason.PROMOTION)

        val bank = BankRules.forSender(sender)
        bank?.templates?.forEach { tpl ->
            val m = tpl.regex.find(t) ?: return@forEach
            val amt = m.named("amt") ?: return@forEach
            val amount = amountFrom(m.named("cur"), amt, defaultCurrency ?: bank.currency?.let(::CurrencyCode)) ?: return@forEach
            return ParseResult.Transaction(
                ParsedMessage(
                    type = tpl.type,
                    amount = amount,
                    last4 = m.named("acct")?.takeLast(4) ?: findLast4(t),
                    merchant = m.named("mer")?.let(::cleanMerchant) ?: findMerchant(t, tpl.type),
                    paymentMode = paymentMode(lower),
                    atmWithdrawal = tpl.type == TransactionType.EXPENSE && ATM.containsMatchIn(lower),
                    bankId = bank.id,
                    confidence = 90,
                    refNo = findRef(t),
                )
            )
        }

        val amount = findAmount(t, defaultCurrency ?: bank?.currency?.let(::CurrencyCode))
            ?: return ParseResult.Skipped(if (verb == null) SkipReason.NOT_FINANCIAL else SkipReason.NO_AMOUNT)
        val type = verb ?: return ParseResult.Skipped(SkipReason.NO_DIRECTION)
        val last4 = findLast4(t)
        val merchant = findMerchant(t, type)
        val confidence = 50 + (if (last4 != null) 15 else 0) + (if (merchant != null) 10 else 0) + (if (bank != null) 10 else 0)
        return ParseResult.Transaction(
            ParsedMessage(
                type = type, amount = amount, last4 = last4, merchant = merchant,
                paymentMode = paymentMode(lower),
                atmWithdrawal = type == TransactionType.EXPENSE && ATM.containsMatchIn(lower),
                bankId = bank?.id, confidence = confidence, refNo = findRef(t),
            )
        )
    }

    /** A named group's text, or null when the template has no such group. */
    private fun MatchResult.named(name: String): String? = runCatching { groups[name]?.value }.getOrNull()

    /** SHA-256 of the normalised text: spots the same message arriving twice without storing it. */
    fun hash(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(normalize(text).lowercase().toByteArray())
            .joinToString("") { "%02x".format(it) }

    internal fun normalize(text: String) = text.replace('\u00A0', ' ').replace(Regex("\\s+"), " ").trim()

    // ---- direction ----

    /** The first direction word wins: "A/c X debited …; Y credited" is our money going out. */
    private fun direction(lower: String): TransactionType? {
        if (UNDONE.containsMatchIn(lower)) return TransactionType.INCOME
        // "We have received your payment" comes from whoever was paid (but a card bill is money into the card).
        if (THEY_GOT_IT.containsMatchIn(lower) && !CREDIT_CARD.containsMatchIn(lower)) return TransactionType.EXPENSE
        // "Rahul paid you", "payment of ₹500 received": words that look like spending, but the money came in.
        val toMe = TO_ME.find(lower)?.range?.first
        if (toMe != null && (TAKEN.find(lower)?.range?.first ?: Int.MAX_VALUE) > toMe) return TransactionType.INCOME
        val d = DEBIT.find(lower)?.range?.first ?: DEBIT_CARD.find(lower)?.range?.first?.takeIf { !CREDIT.containsMatchIn(lower) }
        val c = CREDIT.find(lower)?.range?.first
        return when {
            d == null && c == null -> null
            c == null -> TransactionType.EXPENSE
            d == null -> TransactionType.INCOME
            d <= c -> TransactionType.EXPENSE
            else -> TransactionType.INCOME
        }
    }

    // ---- amount ----

    internal fun findAmount(t: String, fallback: CurrencyCode?): Money? {
        val candidates = (AMOUNT_BEFORE.findAll(t).map { Triple(it.range.first, it.groupValues[1], it.groupValues[2]) } +
            AMOUNT_AFTER.findAll(t).map { Triple(it.range.first, it.groupValues[2], it.groupValues[1]) })
            .sortedBy { it.first }
        for ((pos, cur, num) in candidates) {
            // Skip balances and limits: "Avl Bal INR 5,000", "available limit $900".
            val before = t.substring(maxOf(0, pos - 24), pos).lowercase()
            if (BALANCE_CONTEXT.containsMatchIn(before)) continue
            amountFrom(cur, num, fallback)?.let { return it }
        }
        // No currency written at all ("Amount 500 debited"): only a number right next to an amount word.
        if (fallback == null) return null
        val bare = BARE_AMOUNT.find(t) ?: return null
        return amountFrom(null, bare.groupValues.drop(1).first { it.isNotEmpty() }, fallback)
    }

    private fun amountFrom(currencyToken: String?, number: String, fallback: CurrencyCode?): Money? {
        val currency = currencyToken?.let(::currencyOf) ?: fallback ?: return null
        val value = number(number, currency.minorUnits) ?: return null
        if (value.signum() <= 0) return null
        return runCatching { Money.ofMajor(value, currency) }.getOrNull()
    }

    internal fun currencyOf(token: String): CurrencyCode? {
        val k = token.trim().trimEnd('.').lowercase()
        SYMBOLS[k]?.let { return CurrencyCode(it) }
        val up = token.trim().uppercase()
        return if (up.length == 3 && CurrencyCode.isValid(up)) CurrencyCode(up) else null
    }

    /** "1,234.56", "1.234,56", "12,30", "1,00,000" and "1 234,56" all read the way a person would. */
    internal fun number(raw: String, minorUnits: Int = 2): BigDecimal? {
        val s = raw.replace(" ", "").trimEnd('.', ',')
        if (s.isEmpty()) return null
        val lastComma = s.lastIndexOf(',')
        val lastDot = s.lastIndexOf('.')
        val normalized = when {
            lastComma >= 0 && lastDot >= 0 ->
                if (lastComma > lastDot) s.replace(".", "").replace(',', '.') else s.replace(",", "")
            lastComma >= 0 -> {
                val after = s.length - lastComma - 1
                if (after == 3 || s.count { it == ',' } > 1) s.replace(",", "") else s.replace(',', '.')
            }
            lastDot >= 0 -> {
                val after = s.length - lastDot - 1
                // "1.234" is a thousand in most of Europe, but 1.234 dinars in Kuwait (3 minor units).
                if (s.count { it == '.' } > 1 || (after == 3 && minorUnits != 3 && !s.startsWith("0"))) s.replace(".", "") else s
            }
            else -> s
        }
        return normalized.toBigDecimalOrNull()
    }

    // ---- account, merchant, mode ----

    internal fun findLast4(t: String): String? =
        (ACCOUNT.find(t)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() } ?: MASKED.find(t)?.groupValues?.get(1))?.takeLast(4)

    internal fun findRef(t: String): String? = REF.find(t)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }

    internal fun findMerchant(t: String, type: TransactionType): String? {
        TITLE_SHOP.find(t)?.groupValues?.get(1)?.takeIf { type == TransactionType.EXPENSE && !NOT_A_SHOP.containsMatchIn(it) }
            ?.let(::cleanMerchant)?.let { return it }
        val patterns = if (type == TransactionType.INCOME) INCOME_MERCHANT else EXPENSE_MERCHANT
        for (p in patterns) {
            val m = p.find(t) ?: continue
            cleanMerchant(m.groupValues[1])?.let { return it }
        }
        return null
    }

    internal fun cleanMerchant(raw: String): String? {
        var s = raw.trim().trim('.', ',', ';', ':', '-', '*', '/').trim()
        s = s.replace(Regex("(?i)^(vpa|upi|pos|merchant)\\s+"), "").trim()
        s = s.replace(Regex("\\s+"), " ").replace(Regex("\\s+\\+?\\d{6,}$"), "").take(40).trim()
        if (s.length < 2 || s.none(Char::isLetter)) return null
        if (s.lowercase() in NOT_MERCHANTS || s.lowercase().startsWith("your ") || s.lowercase().startsWith("a/c")) return null
        return MerchantNames.tidy(s)
    }

    private fun paymentMode(lower: String): String? = when {
        Regex("\\b(upi|vpa)\\b").containsMatchIn(lower) -> RegionDefaults.UPI
        ATM.containsMatchIn(lower) -> RegionDefaults.CASH
        Regex("\\b(card|pos)\\b").containsMatchIn(lower) -> RegionDefaults.CARD
        Regex("\\b(neft|imps|rtgs|ach|net ?banking|wire|sepa|bank transfer|zelle)\\b").containsMatchIn(lower) -> RegionDefaults.BANK_TRANSFER
        Regex("\\bwallet\\b").containsMatchIn(lower) -> RegionDefaults.WALLET
        else -> null
    }

    // ---- patterns ----

    private val SYMBOLS = mapOf(
        "rs" to "INR", "inr" to "INR", "₹" to "INR", "rupees" to "INR",
        "$" to "USD", "us$" to "USD", "usd" to "USD",
        "€" to "EUR", "eur" to "EUR", "£" to "GBP", "gbp" to "GBP",
        "aed" to "AED", "sgd" to "SGD", "s$" to "SGD", "a$" to "AUD", "aud" to "AUD", "c$" to "CAD", "cad" to "CAD",
        "¥" to "JPY", "jpy" to "JPY", "chf" to "CHF", "zar" to "ZAR", "kes" to "KES", "ksh" to "KES",
        "r$" to "BRL", "brl" to "BRL", "sar" to "SAR", "qar" to "QAR", "kwd" to "KWD", "bhd" to "BHD", "omr" to "OMR",
        "npr" to "NPR", "lkr" to "LKR", "pkr" to "PKR", "bdt" to "BDT", "myr" to "MYR", "rm" to "MYR", "php" to "PHP", "₱" to "PHP",
    )

    /** Known symbols and codes (any case), or any other ISO code written in capitals. */
    private const val CUR = "((?i:rs\\.?|inr|₹|rupees|us\\$|usd|r\\$|s\\$|a\\$|c\\$|\\$|eur|€|gbp|£|aed|sgd|aud|cad|jpy|¥|chf|zar|kes|ksh|brl|sar|qar|kwd|bhd|omr|npr|lkr|pkr|bdt|myr|php|₱)|\\b[A-Z]{3}\\b)"
    private const val NUM = "([0-9][0-9,.]*[0-9]|[0-9])"

    /** Currency first: "INR 1,234.50", "Rs.500", "$12.30". */
    private val AMOUNT_BEFORE = Regex("(?<![A-Za-z])$CUR\\s?$NUM")
    /** Currency after: "12.30 USD", "12,30 €". */
    private val AMOUNT_AFTER = Regex("$NUM\\s?(?i:(rs\\.?|inr|₹|usd|eur|€|gbp|£|aed|sgd|aud|cad|jpy|chf|zar|kes|brl|sar|myr|php)(?![a-z]))")

    private val BARE_AMOUNT = Regex(
        "(?i)\\b(?:amount|amt|of|by)\\s*:?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,3})?)(?![0-9/:-])|" +
            "\\b([0-9][0-9,]*(?:\\.[0-9]{1,3})?)\\s+(?:debited|credited|spent|paid|withdrawn)\\b"
    )

    private val BALANCE_CONTEXT = Regex("\\b(bal|balance|limit|outstanding|avl|available|min(imum)? (amt|amount) due|total due)[\\s.:a-z]*$")

    private val DEBIT = Regex(
        "\\b(debited|debit(?! card)|dr\\b|spent|paid|payment of|purchase|purchased|withdrawn|withdrawal|sent|transferred to|charged|" +
            "used (at|for|on)|txn of|transaction of|you made a|a charge of|deducted|auto-?debit(ed)?|" +
            // A few common words in other languages; full multilingual parsing comes with the AI engine.
            "bezahlt|kartenzahlung|abbuchung|belastet|compra|cargo|pago realizado|paiement|débit|retrait|pagamento|compra aprovada)"
    )
    private val CREDIT = Regex(
        "\\b(credited|credit of|cr\\b|received|deposited|deposit of|refund(ed)?|reversed|reversal|added to your|you got|" +
            "gutschrift|zahlungseingang|abono|recibiste|depósito|virement reçu|crédité|recebido|pix recebido|você recebeu)"
    )
    private val DEBIT_CARD = Regex("\\bdebit card\\b")
    private val CREDIT_CARD = Regex("\\b(credit card|card ending|card (no|xx))")
    /** Money that certainly left the account. */
    private val TAKEN = Regex("\\b(debited|deducted|withdrawn|spent)\\b")
    private val UNDONE = Regex("\\b(has been|was|is) (reversed|refunded)\\b")
    private val THEY_GOT_IT = Regex(
        "\\b(received|thank you for|thanks for) your ([a-z]+ )?payment\\b|\\byour ([a-z]+ )?payment\\b(?!.{0,60}\\bfrom\\b).{0,60}?\\b(received|successful)\\b"
    )
    private val TO_ME = Regex(
        "\\b(paid|sent|transferred|gave) ((rs\\.?|inr|₹|\\$|€|£)? ?[0-9][0-9,.]* )?(to )?you\\b(?!r)|" +
            "\\b(sent|transferred) to your (a/?c|acct|account|bank)|" +
            "\\b(payment|txn|transaction|transfer|deposit|amount|money)\\b.{0,40}?\\b(received\\b(?! by)|credited (to|in|into) (your|a/?c|acct|account))"
    )
    /** 12 digits after a reference word, or between slashes ("UPI/P2M/634512345678/"). */
    private val REF = Regex("(?i)\\b(?:upi|ref|refno|reference|rrn|utr|txn|imps)\\b[^0-9]{0,20}([0-9]{12})(?![0-9])|/([0-9]{12})(?=/)")
    private val OTP = Regex(
        "\\b(otp|one[- ]time (pass(word|code)|code)|verification code|security code|passcode)\\b[^.]{0,40}?(\\bis\\b|:|-)?\\s*\\d{4,8}\\b|" +
            "\\b\\d{4,8}\\s+is\\s+(your|the)\\s+(otp|one[- ]time|verification|security)|\\b(otp|one[- ]time password) (for|to)\\b"
    )
    private val FAILED = Regex("\\b(failed|declined|unsuccessful|could not be (processed|completed)|was not (processed|successful)|insufficient (funds|balance)|has been rejected)\\b")
    private val PENDING = Regex(
        "\\b(will be debited|is due( on| by)?|due date|minimum (amount|amt) due|payment (is )?due|requested (money|rs|inr|₹|\\$)|" +
            "collect request|has requested|bill (generated|is generated)|statement (is )?(generated|ready)|mandate (created|registered)|scheduled (for|on))\\b"
    )
    private val PROMO = Regex(
        "\\b(offer|pre-?approved|eligible|apply now|apply at|t&c|tnc|limited period|hurry|win|winner|congratulations|voucher|coupon|discount|" +
            "upto|up to|click|bit\\.ly|loan of|emi starting|get flat|get up)\\b"
    )
    /** Promotions that borrow transaction words: "get Rs 500 credited when you …". */
    private val PROMO_STRONG = Regex("\\b(pre-?approved|apply now|t&c apply|tnc apply|when you (spend|pay|shop)|on (spends|transactions) of|limited period|click here)\\b")
    private val ATM = Regex("\\b(atm|cash withdrawal|withdrawn at|cash wdl)\\b")

    private val ACCOUNT = Regex(
        "(?i)\\b(?:a/?c|acct|account|card|ac)(?:\\s*(?:no\\.?|number|ending(?:\\s+(?:in|with))?|[:#-]))*\\s*[xX*•.]{1,12}\\s?(\\d{3,6})\\b|" +
            "(?i)\\bending(?:\\s+(?:in|with))?\\s*[xX*•.]*\\s?(\\d{4})\\b"
    )
    private val MASKED = Regex("(?:[xX*•]{2,})(\\d{4})\\b")

    private const val STOP = "(?=\\s+(?:on|via|for|using|with|ref|txn|avl|from|at|upi|by|dated|received|credited|debited|spent|paid|was|is|has|\\d{1,2}[-/])\\b|[,;(]|\\.(?:\\s|$)|\\s+-|$)"
    /** "SWIGGY. You paid ₹450": payment apps put the shop in the title. "Airtel: We have received your payment". */
    private val TITLE_SHOP = Regex("^([A-Za-z][A-Za-z0-9 &'\\-]{1,40}?)\\s*[.:!]\\s+(?i:you(?:'ve)? (?:paid|sent)|paid|we(?: have|'ve)? received your)\\b")
    private val NOT_A_SHOP = Regex("(?i)\\b(bank|payments?|paid|sent|money|alert|transactions?|upi|debit(ed)?|credit(ed)?|success(ful)?|google pay|gpay|phonepe|paytm|bhim|cred|dear|update|info)\\b")
    private const val AMT_NEXT = "(?=\\s+(?i:rs\\.?|inr|₹|\\$|€|£)\\s?[0-9])"
    private val EXPENSE_MERCHANT = listOf(
        // "to VPA 98765@ybl SHARMA STORE on" / "(SHARMA STORE)": the name beats the handle.
        Regex("(?i)\\bto\\s+(?:vpa\\s+)?[A-Za-z0-9._\\-]+@[A-Za-z]+(?![A-Za-z])\\s*\\(?\\s*(?!on\\b|via\\b|ref|upi|not\\b|if\\b|from\\b|dated\\b|avl)([A-Za-z][A-Za-z0-9 &'.\\-]{2,40}?)(?=\\)|$STOP)"),
        Regex("(?i)\\bupi/(?:p2[am]|dr|cr)/\\d+/([A-Za-z][A-Za-z0-9 &'.\\-]{1,40})"),
        Regex("\\b(?i:paid|sent)\\s+(?!(?i:you|to|for|via|from|by|using|on|at)\\b)([A-Za-z][A-Za-z0-9 &'.]{1,40}?)$AMT_NEXT"),
        Regex("(?i)\\b(?:at|@)\\s+([A-Za-z][A-Za-z0-9 &'._*\\-/]{1,40}?)$STOP"),
        Regex("(?i)\\bto\\s+(?:vpa\\s+)?([A-Za-z0-9._\\-]+@[A-Za-z]+)"),
        Regex("(?i)\\b(?:paid to|sent to|transferred to|towards|to)\\s+([A-Za-z][A-Za-z0-9 &'.\\-]{1,40}?)$STOP"),
        Regex("(?i)\\btransaction with\\s+([A-Za-z0-9][A-Za-z0-9 &'.*\\-]{1,40}?)$STOP"),
        Regex(";\\s*([A-Za-z][A-Za-z0-9 &'.\\-]{1,40}?)\\s+credited"),
        Regex("(?i)\\binfo:?\\s*([A-Za-z][A-Za-z0-9 &'._*\\-/]{1,40}?)(?=[.;]|$)"),
    )
    private val INCOME_MERCHANT = listOf(
        Regex("(?:^|[.:!]\\s+)([A-Za-z][A-Za-z &']{1,40}?)\\s+(?i:(?:has )?(?:paid|sent|transferred))\\s+(?i:(?:(?:rs\\.?|inr|₹|\\$|€|£)?\\s?[0-9][0-9,.]*\\s+)?(?:to )?you)\\b"),
        Regex("(?i)\\bfrom\\s+(?:vpa\\s+)?[A-Za-z0-9._\\-]+@[A-Za-z]+(?![A-Za-z])\\s*\\(?\\s*(?!on\\b|via\\b|ref|upi|avl)([A-Za-z][A-Za-z0-9 &'.\\-]{2,40}?)(?=\\)|$STOP)"),
        Regex("(?i)\\bupi/(?:p2[am]|dr|cr)/\\d+/([A-Za-z][A-Za-z0-9 &'.\\-]{1,40})"),
        Regex("(?i)\\bfrom\\s+(?:vpa\\s+)?([A-Za-z0-9._\\-]+@[A-Za-z]+)"),
        Regex("(?i)\\b(?:from|by)\\s+([A-Za-z][A-Za-z0-9 &'.\\-]{1,40}?)$STOP"),
        Regex("(?i)\\brefund from\\s+([A-Za-z][A-Za-z0-9 &'.\\-]{1,40}?)$STOP"),
        Regex("(?i)\\binfo:?\\s*([A-Za-z][A-Za-z0-9 &'._*\\-/]{1,40}?)(?=[.;]|$)"),
    )
    private val NOT_MERCHANTS = setOf("your", "you", "a/c", "ac", "account", "the", "card", "your account", "your card", "bank", "upi", "vpa", "net banking", "atm")
}
