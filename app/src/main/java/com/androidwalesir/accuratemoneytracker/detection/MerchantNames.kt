package com.androidwalesir.accuratemoneytracker.detection

import java.util.Locale

/**
 * Turns what banks write into the name a person would use: "PAYU*SWIGGY BANGALORE" and "swiggy.rzp@icici"
 * are both Swiggy. Returns null when nothing readable is left (a QR code id or a phone number), because
 * "Money out" is more honest than "paytmqr28100505".
 */
object MerchantNames {

    fun tidy(raw: String): String? {
        var s = raw.trim()
        val handle = HANDLE.matchEntire(s)
        if (handle != null) {
            val id = handle.groupValues[1]
            if (MACHINE_ID.containsMatchIn(id)) return null
            s = id.split('.', '_', '-').filterNot { it.lowercase() in HANDLE_NOISE }.joinToString(" ").replace(Regex("\\d+$"), "")
        }
        s = s.replace(GATEWAY, "").replace(TITLE, "").replace(Regex("(?i)^www\\."), "")
        brand(s)?.let { return it.name }
        s = s.replace(Regex("(?i)\\.(com|in|co\\.in|net|org)\\b.*$"), "")
            .replace(Regex("[*_|]+"), " ")
            .replace(Regex("\\s+#?\\d{3,}$"), "")
            .replace(Regex("\\s+"), " ").trim(' ', '.', ',', '-', '/', ':', ';')
        while (true) s = s.replace(COMPANY, "").trim(' ', '.', ',').also { if (it == s) return finish(it) }
    }

    /** A well-known shop or service named in the user's own words. */
    fun brandIn(text: String): String? = brand(text)?.name

    /** Where payments to a well-known brand usually belong: the `nameResKey` of a built-in category. */
    fun categoryKey(merchant: String): String? = brand(merchant)?.category

    private fun brand(text: String): Brand? = BRANDS.firstOrNull { it.pattern.containsMatchIn(text) }

    private fun finish(s: String): String? {
        if (s.count(Char::isLetter) < 2) return null
        // Shouting or all-lowercase text gets capitals; "DMart" and "Pret A Manger" are already right.
        if (s != s.uppercase(Locale.ROOT) && s != s.lowercase(Locale.ROOT)) return s
        return s.split(' ').joinToString(" ") { w ->
            // No vowels: an abbreviation (KFC, HPCL).
            if (w.length in 2..5 && w == w.uppercase(Locale.ROOT) && w.none { it in "AEIOUY" }) w
            else w.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
        }
    }

    private val HANDLE = Regex("([A-Za-z0-9._\\-]+)@[A-Za-z][A-Za-z0-9.]*")
    /** Handles made by a QR code or a payment machine, or a bare phone number. */
    private val MACHINE_ID = Regex("(?i)^(paytmqr|paytm-?\\d|bharatpe|q\\d{5}|gpay-?\\d|vyapar\\.|eazypay|getepay|ezetap|ibkpos|pos\\.?\\d|mab\\.|ombk|msr|\\+?\\d{8,})")
    private val HANDLE_NOISE = setOf("rzp", "razorpay", "payu", "paytm", "bdpg", "billdesk", "cf", "cashfree", "juspay", "upi", "online", "pay", "ccpay", "payments", "merchant", "wdl")
    /** The payment company in front of the shop: "PAYU*SWIGGY", "SQ *BLUE BOTTLE", "PAYPAL *STEAM". */
    private val GATEWAY = Regex("(?i)^(paypal|payu|pyu|raz|rzp|razorpay|ccavenue|cca|billdesk|bdsk|cashfree|ppsl|paytm|phonepe|sq|tst|sumup|zettle|sp|ecom|pos|upi|vpa)\\s*[*_/:\\-]+\\s*(?=[A-Za-z]{3})")
    private val TITLE = Regex("(?i)^(mr|mrs|ms|m/s|shri|smt|sri)\\.?\\s+(?=[A-Za-z]{2})")
    private val COMPANY = Regex("(?i)\\s+(pvt\\.?|private|ltd\\.?|limited|llp|llc|inc\\.?|plc|gmbh|p)$")

    /**
     * Well-known names, including the company behind them when the bank writes that. First match wins. [category] is the
     * built-in category (`nameResKey`) most of its payments belong to; none for a wallet, which can pay for anything.
     */
    private class Brand(pattern: String, val name: String, val category: String? = null) { val pattern = Regex("(?i)\\b($pattern)") }

    private val BRANDS = listOf(
        Brand("swiggy instamart|instamart", "Swiggy Instamart", "groceries"), Brand("swiggy|bundl tech", "Swiggy", "food_delivery"),
        Brand("zomato", "Zomato", "food_delivery"), Brand("blinkit|grofers|blink commerce", "Blinkit", "groceries"),
        Brand("zepto|kiranakart", "Zepto", "groceries"), Brand("bigbasket|big basket|innovative retail", "BigBasket", "groceries"),
        Brand("amazon pay|amazonpay", "Amazon Pay"), Brand("amazon prime|prime video", "Amazon Prime", "subscriptions"),
        Brand("amazon|amzn", "Amazon", "shopping"), Brand("flipkart", "Flipkart", "shopping"), Brand("myntra", "Myntra", "shopping"),
        Brand("meesho|fashnear", "Meesho", "shopping"), Brand("nykaa", "Nykaa", "personal_care"), Brand("ajio\\b", "AJIO", "shopping"),
        Brand("uber ?eats", "Uber Eats", "food_delivery"), Brand("uber\\b", "Uber", "taxi"),
        Brand("olacabs|ola cabs|ani technologies", "Ola", "taxi"), Brand("rapido|roppen", "Rapido", "taxi"),
        Brand("irctc", "IRCTC", "travel"), Brand("makemytrip", "MakeMyTrip", "travel"), Brand("redbus", "redBus", "travel"),
        Brand("bookmyshow|bigtree ent", "BookMyShow", "entertainment"), Brand("netflix", "Netflix", "subscriptions"),
        Brand("spotify", "Spotify", "subscriptions"), Brand("hotstar", "Hotstar", "subscriptions"), Brand("youtube", "YouTube", "subscriptions"),
        Brand("google play", "Google Play", "subscriptions"), Brand("apple\\.com|itunes", "Apple", "subscriptions"),
        Brand("airtel", "Airtel", "phone_internet"), Brand("reliance jio|jio\\b", "Jio", "phone_internet"),
        Brand("vodafone|vi prepaid", "Vi", "phone_internet"), Brand("d ?mart|avenue supermart", "DMart", "groceries"),
        Brand("starbucks", "Starbucks", "coffee"), Brand("mcdonald|hardcastle rest", "McDonald's", "restaurants"),
        Brand("domino", "Domino's", "restaurants"), Brand("decathlon", "Decathlon", "shopping"), Brand("ikea\\b", "IKEA", "shopping"),
    )
}
