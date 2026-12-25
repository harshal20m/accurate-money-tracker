package com.androidwalesir.accuratemoneytracker.detection

import com.androidwalesir.accuratemoneytracker.core.locale.DefaultCategories
import org.junit.Assert.assertNull
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType.EXPENSE
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType.INCOME
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Fixture messages, written in the style of real alerts (amounts, names and numbers are made up).
 * Each case: what the parser must find, or why it must skip.
 */
class MessageParserTest {

    private data class Expect(
        val type: TransactionType, val minor: Long, val currency: String,
        val last4: String? = null, val merchant: String? = null, val bank: String? = null,
        val mode: String? = null, val atm: Boolean = false,
    )

    private fun check(sender: String?, text: String, e: Expect, default: String? = null) {
        val r = MessageParser.parse(text, sender, default?.let(::CurrencyCode))
        assertTrue("expected a transaction from: $text, got $r", r is ParseResult.Transaction)
        val p = (r as ParseResult.Transaction).parsed
        val where = "\n  in: $text\n  got: $p"
        assertEquals("type$where", e.type, p.type)
        assertEquals("amount$where", e.minor, p.amount.minor)
        assertEquals("currency$where", e.currency, p.amount.currency.code)
        assertEquals("last4$where", e.last4, p.last4)
        if (e.merchant != null) assertEquals("merchant$where", e.merchant, p.merchant)
        assertEquals("bank$where", e.bank, p.bankId)
        if (e.mode != null) assertEquals("mode$where", e.mode, p.paymentMode)
        assertEquals("atm$where", e.atm, p.atmWithdrawal)
    }

    private fun skip(sender: String?, text: String, reason: SkipReason) {
        val r = MessageParser.parse(text, sender)
        assertEquals("for: $text", ParseResult.Skipped(reason), r)
    }

    // ---------- Bank templates ----------

    @Test fun wordsThatLookLikeSpendingButMoneyCameIn() {
        check(null, "Rahul Sharma paid you ₹500.00", Expect(INCOME, 50000, "INR", merchant = "Rahul Sharma"))
        check(null, "Rahul sent ₹500 to you", Expect(INCOME, 50000, "INR"))
        check(null, "Payment of Rs 500.00 received from Rahul Sharma", Expect(INCOME, 50000, "INR", merchant = "Rahul Sharma"))
        check(null, "Transaction of Rs.750.00 credited to your account XX1234", Expect(INCOME, 75000, "INR", "1234"))
        check(null, "Your Debit Card XX1234 has been credited with Rs 300 towards refund", Expect(INCOME, 30000, "INR", "1234", mode = "CARD"))
    }

    @Test fun moneyThatWentOutStaysOut() {
        check(null, "You paid ₹500 to Rahul", Expect(EXPENSE, 50000, "INR"))
        check(null, "Airtel: We have received your payment of Rs 299. Thank you!", Expect(EXPENSE, 29900, "INR"))
        check(null, "Rs 299 debited from A/c XX1234 for transaction. Amount credited to your beneficiary account", Expect(EXPENSE, 29900, "INR", "1234"))
        check(null, "Debit Card XX1234 transaction INR 800 at DMART", Expect(EXPENSE, 80000, "INR", "1234", merchant = "DMart", mode = "CARD"))
    }

    private fun merchantIn(text: String, sender: String? = null): String? =
        (MessageParser.parse(text, sender, CurrencyCode("INR")) as ParseResult.Transaction).parsed.merchant

    @Test fun shopNamesFromRealWordings() {
        // Payment apps put the shop in the title.
        assertEquals("Swiggy", merchantIn("SWIGGY. You paid ₹450.00"))
        assertEquals("Sharma Medical Store", merchantIn("SHARMA MEDICAL STORE. You paid ₹450.00"))
        assertEquals("Airtel", merchantIn("Airtel: We have received your payment of Rs 299. Thank you!"))
        assertNull(merchantIn("Payment successful. You paid ₹450"))
        assertNull(merchantIn("HDFC Bank. Rs 450.00 debited from a/c XX1234"))
        // The name beats the UPI handle next to it.
        assertEquals("Sharma Store", merchantIn("Rs 90.00 debited from a/c **1234 on 18-12-26 to VPA 9876543210@ybl SHARMA STORE on 18-12-26"))
        assertEquals("Sharma Store", merchantIn("Rs 90.00 debited from a/c **1234 to VPA q12345678@ybl (SHARMA STORE). Ref 634512345678"))
        assertEquals("Zomato", merchantIn("Rs 90.00 debited from a/c **1234 to VPA zomato.payu@hdfcbank on 18-12-26"))
        assertEquals("Green Mart", merchantIn("INR 90.00 debited A/c no. XX1234 UPI/P2M/634512345678/GREEN MART/HDFC"))
        assertEquals("Rahul Sharma", merchantIn("You paid Rahul Sharma ₹500 via UPI"))
        assertEquals("Rahul Sharma", merchantIn("Google Pay. Rahul Sharma paid you ₹500.00"))
    }

    @Test fun merchantNamesAreReadable() {
        mapOf(
            "PAYU*SWIGGY BANGALORE" to "Swiggy", "BUNDL TECHNOLOGIES PVT LTD" to "Swiggy", "swiggy.rzp@icici" to "Swiggy",
            "AMZN Mktp IN" to "Amazon", "AMAZON PAY INDIA PRIVATE LIMITED" to "Amazon Pay", "ANI TECHNOLOGIES" to "Ola",
            "SQ *BLUE BOTTLE COFFEE" to "Blue Bottle Coffee", "WWW.CROMA.COM" to "Croma", "KFC" to "KFC", "SAPPHIRE FOODS INDIA LIMITED" to "Sapphire Foods India",
            "rahul.sharma92@okaxis" to "Rahul Sharma", "Mr RAVI KUMAR" to "Ravi Kumar", "Pret A Manger" to "Pret A Manger", "UBEROI HOTELS" to "Uberoi Hotels",
            "paytmqr28100505@paytm" to null, "9876543210@ybl" to null, "BHARATPE.90012345@fbpe" to null,
        ).forEach { (raw, want) -> assertEquals(raw, want, MerchantNames.tidy(raw)) }
    }

    /** Every brand names a category the app really starts with. */
    @Test fun brandsKnowTheirCategory() {
        assertEquals("food_delivery", MerchantNames.categoryKey("PAYU*SWIGGY BANGALORE"))
        assertEquals("groceries", MerchantNames.categoryKey("Swiggy Instamart"))
        assertEquals("food_delivery", MerchantNames.categoryKey("Uber Eats"))
        assertEquals("taxi", MerchantNames.categoryKey("UBER INDIA"))
        assertNull("a wallet pays for anything", MerchantNames.categoryKey("Amazon Pay"))
        assertNull(MerchantNames.categoryKey("Sharma Stores"))
        val known = DefaultCategories.forRegion("IN").flatMap { listOf(it.key) + it.children.map { c -> c.key } }.toSet()
        listOf("Swiggy", "Blinkit", "Amazon", "Amazon Prime", "Nykaa", "Uber", "IRCTC", "BookMyShow", "Jio", "Starbucks", "Domino's")
            .forEach { assertTrue(it, MerchantNames.categoryKey(it) in known) }
    }

    @Test fun referenceNumbers() {
        assertEquals("634512345678", MessageParser.findRef("Sent Rs.250 To Ramesh On 18/12/26 Ref 634512345678 Not You?"))
        assertEquals("634512345678", MessageParser.findRef("INR 90 debited. Info- UPI/P2M/634512345678/SHOP"))
        assertNull(MessageParser.findRef("Call 18002586161 or 919876543210"))
    }

    @Test fun hdfc() {
        check("VM-HDFCBK", "Spent Rs.450.00 From HDFC Bank Card x1234 At SWIGGY On 2026-12-18:13:45:10 Not You? Call 18002586161",
            Expect(EXPENSE, 45000, "INR", "1234", "Swiggy", "hdfc", "CARD"))
        check("AD-HDFCBK-S", "Sent Rs.250.00 From HDFC Bank A/C *1234 To Ramesh Kumar On 18/12/26 Ref 634512345678 Not You? Call 18002586161/SMS BLOCK UPI to 7308080808",
            Expect(EXPENSE, 25000, "INR", "1234", "Ramesh Kumar", "hdfc", "UPI"))
        check("VM-HDFCBK", "Credit Alert! Rs.1500.00 credited to HDFC Bank A/c XX1234 on 18-12-26 from VPA priya@okaxis (UPI 634512345678)",
            Expect(INCOME, 150000, "INR", "1234", "Priya", "hdfc", "UPI"))
    }

    @Test fun icici() {
        check("JD-ICICIB", "ICICI Bank Acct XX123 debited for Rs 299.00 on 18-Dec-26; NETFLIX credited. UPI:634512345678. Call 18002662 for dispute. SMS BLOCK 123 to 9215676766.",
            Expect(EXPENSE, 29900, "INR", "123", "Netflix", "icici", "UPI"))
        check("VK-ICICIT", "INR 1,250.00 spent using ICICI Bank Card XX4321 on 18-Dec-26 on AMAZON PAY. Avl Limit: INR 48,750.00. If not you, call 1800 2662/SMS BLOCK 4321 to 9215676766",
            Expect(EXPENSE, 125000, "INR", "4321", "Amazon Pay", "icici", "CARD"))
        check("JM-ICICIB", "Dear Customer, Acct XX123 is credited with Rs 52,000.00 on 18-Dec-26 from ACME TECH PAYROLL. UPI:634512345679-ICICI Bank.",
            Expect(INCOME, 5200000, "INR", "123", "Acme Tech Payroll", "icici"))
    }

    @Test fun sbi() {
        check("VM-SBIUPI", "Dear UPI user A/C X1234 debited by 120.0 on date 18Dec26 trf to SHARMA STORE Refno 634512345678. If not u? call 1800111109. -SBI",
            Expect(EXPENSE, 12000, "INR", "1234", "Sharma Store", "sbi", "UPI"))
        check("BZ-SBIINB", "Dear SBI User, your A/c X1234-credited by Rs.5000 on 18Dec26 transfer from RAHUL VERMA Ref No 634512345678 -SBI",
            Expect(INCOME, 500000, "INR", "1234", "Rahul Verma", "sbi"))
        check("AX-ATMSBI", "Dear Customer, Rs.2000 withdrawn at SBI ATM S1NB000123 from A/cX1234 on 18Dec26 Transaction Number 1234. Available Balance Rs.10000. If not withdrawn by you, call 1800111109.",
            Expect(EXPENSE, 200000, "INR", "1234", bank = "sbi", mode = "CASH", atm = true))
    }

    @Test fun axisAndKotak() {
        check("VM-AXISBK", "INR 899.00 debited from A/c no. XX1234 on 18-12-2026 at 14:22:05 IST. Info- UPI/P2M/634512345678/ZOMATO. Avl Bal- INR 12,345.67. Not you? SMS BLOCKALL to 919951860002",
            Expect(EXPENSE, 89900, "INR", "1234", "Zomato", "axis", "UPI"))
        check("AD-AXISBK", "INR 3,499.00 spent on Axis Bank Card no. XX9876 at MYNTRA on 18-12-26 at 20:11:45. Avl Lmt INR 96,501.00. Not you? SMS BLOCK 9876 to 919951860002",
            Expect(EXPENSE, 349900, "INR", "9876", "Myntra", "axis", "CARD"))
        check("VM-KOTAKB", "Sent Rs.150.00 from Kotak Bank AC X1234 to chaiwala@ybl on 18-12-26.UPI Ref 634512345678. Not you, https://kotak.com/KBANKT/Fraud",
            Expect(EXPENSE, 15000, "INR", "1234", "Chaiwala", "kotak", "UPI"))
        check("VM-KOTAKB", "Received Rs.2000.00 in your Kotak Bank AC X1234 from anita@okicici on 18-12-26.UPI Ref:634512345678.",
            Expect(INCOME, 200000, "INR", "1234", "Anita", "kotak", "UPI"))
    }

    @Test fun usBanks() {
        check("com.chase.sig.android", "You made a $25.43 transaction with STARBUCKS STORE 1234 on Dec 18, 2026 at 8:02 AM ET on your Chase Freedom card ending in 4321.",
            Expect(EXPENSE, 2543, "USD", "4321", "Starbucks", "chase", "CARD"))
        check("Chase", "You received a $1,200.00 direct deposit from ACME CORP PAYROLL to your account ending in 9876.",
            Expect(INCOME, 120000, "USD", "9876", "Acme Corp Payroll", "chase"))
        check("com.americanexpress.android.acctsvcs.us", "Amex: A charge of $54.20 at WHOLE FOODS was made on your Platinum Card ending in 1001.",
            Expect(EXPENSE, 5420, "USD", "1001", "Whole Foods", "amex"))
    }

    // ---------- Generic fallback (unknown senders, other countries) ----------

    @Test fun genericEnglish() {
        check("BANKXYZ", "Your a/c no. XXXXXXXX5678 is debited for INR 2,345.50 on 18-12-2026 towards NEFT to Landlord Rent.",
            Expect(EXPENSE, 234550, "INR", "5678", mode = "BANK_TRANSFER"))
        check(null, "Rs 75 paid to Uber India via UPI. Ref 123456.", Expect(EXPENSE, 7500, "INR", null, "Uber", mode = "UPI"))
        check("Monzo", "You spent £4.50 at Pret A Manger.", Expect(EXPENSE, 450, "GBP", null, "Pret A Manger"))
        check("Revolut", "Refund of €19,99 from Zalando received", Expect(INCOME, 1999, "EUR", null, "Zalando"))
        check("bank", "Card ending 4242 was charged USD 12.00 at NETFLIX.COM", Expect(EXPENSE, 1200, "USD", "4242", "Netflix", mode = "CARD"))
        check("Emirates NBD", "Purchase of AED 230.00 with Debit Card ending 7788 at CARREFOUR DXB. Avl balance AED 4,100.00",
            Expect(EXPENSE, 23000, "AED", "7788", "Carrefour DXB"))
        check("MPESA", "QAB12CD34E Confirmed. Ksh1,500.00 sent to JOHN DOE 0712345678 on 18/12/26 at 9:15 AM. New M-PESA balance is Ksh3,250.00.",
            Expect(EXPENSE, 150000, "KES", null, "John Doe"))
        check(null, "Salary of INR 85,000.00 credited to your A/c XX9012 on 01-Dec-26.", Expect(INCOME, 8500000, "INR", "9012"))
        check(null, "Rs.1,00,000 debited from a/c **3456 for RTGS", Expect(EXPENSE, 10000000, "INR", "3456", mode = "BANK_TRANSFER"))
    }

    @Test fun currenciesAndNumbers() {
        check(null, "¥1,200 paid at LAWSON", Expect(EXPENSE, 1200, "JPY", null, "Lawson"))
        check(null, "KWD 12.345 debited from card ending 1111", Expect(EXPENSE, 12345, "KWD", "1111"))
        check(null, "Kartenzahlung 12,30 EUR bei REWE", Expect(EXPENSE, 1230, "EUR"))
        check(null, "Pix recebido de Maria: R$ 150,00", Expect(INCOME, 15000, "BRL"))
        // No currency in the text: the account's currency is used.
        check(null, "Amount 500 debited from your account XX1234", Expect(EXPENSE, 50000, "INR", "1234"), default = "INR")
        assertEquals(BigDecimal("1234.56"), MessageParser.number("1.234,56"))
        assertEquals(BigDecimal("1234.56"), MessageParser.number("1,234.56"))
        assertEquals(BigDecimal("100000"), MessageParser.number("1,00,000"))
        assertEquals(BigDecimal("12.3"), MessageParser.number("12,3"))
        assertEquals(BigDecimal("1000"), MessageParser.number("1,000"))
    }

    @Test fun balancesAreNotTheAmount() {
        check(null, "Avl Bal INR 9,999.00. Rs 250 spent on card XX1234 at DMart", Expect(EXPENSE, 25000, "INR", "1234", "DMart"))
    }

    // ---------- Must be skipped ----------

    @Test fun skipsOtps() {
        skip("VM-HDFCBK", "123456 is your OTP for txn of Rs 2,000.00 at AMAZON on HDFC Bank card x1234. Valid for 5 mins. Do not share.", SkipReason.OTP)
        skip("JD-ICICIB", "OTP for transaction of INR 5,000 on ICICI Bank card XX4321 is 908172. Never share it with anyone.", SkipReason.OTP)
        skip("Chase", "Chase: Your one-time code is 445566. Don't share it.", SkipReason.OTP)
    }

    @Test fun skipsPromotions() {
        skip("VM-HDFCBK", "Congratulations! You are pre-approved for a Personal Loan of Rs 5,00,000. Apply now: hdfc.bank/pl T&C apply", SkipReason.PROMOTION)
        skip("AD-SWIGGY", "Get flat Rs 100 cashback when you pay with UPI on orders above Rs 499. T&C apply.", SkipReason.PROMOTION)
        skip("AMAZON", "Big sale! Up to 70% off. Shop now", SkipReason.PROMOTION)
    }

    @Test fun skipsFailedPendingAndReminders() {
        skip("VM-SBIUPI", "Your UPI transaction of Rs 500 to SHARMA STORE has failed. Amount if debited will be refunded.", SkipReason.FAILED)
        skip("JD-ICICIB", "Transaction of INR 2,000 on card XX4321 declined due to insufficient balance.", SkipReason.FAILED)
        skip("VM-HDFCBK", "Payment of Rs 1,234 towards your HDFC Credit Card XX1234 is due on 25-Dec-26. Minimum amount due Rs 500.", SkipReason.PENDING_OR_REMINDER)
        skip("VM-AXISBK", "rahul@okaxis has requested Rs 300 from you on UPI. Approve in your UPI app.", SkipReason.PENDING_OR_REMINDER)
        skip("VM-KOTAKB", "Rs 499 will be debited from your account on 20-Dec-26 for NETFLIX autopay.", SkipReason.PENDING_OR_REMINDER)
    }

    @Test fun skipsNonFinancial() {
        skip("Mom", "Dinner at 8?", SkipReason.NOT_FINANCIAL)
        skip("VM-AIRTEL", "Your Airtel data pack is about to expire.", SkipReason.NOT_FINANCIAL)
        // Balance-only message: an amount, but nothing happened.
        skip("VM-SBIINB", "Your A/c XX1234 balance is Rs 10,000 as on 18-12-26.", SkipReason.NOT_FINANCIAL)
    }

    @Test fun hashIgnoresWhitespaceAndCase() {
        assertEquals(MessageParser.hash("Rs 500 spent  at X"), MessageParser.hash("rs 500 SPENT at x "))
        assertNotEquals(MessageParser.hash("Rs 500 spent at X"), MessageParser.hash("Rs 501 spent at X"))
    }
}
