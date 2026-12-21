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
        BRANDS.firstOrNull { (pattern, _) -> pattern.containsMatchIn(s) }?.let { return it.second }
        s = s.replace(Regex("(?i)\\.(com|in|co\\.in|net|org)\\b.*$"), "")
            .replace(Regex("[*_|]+"), " ")
            .replace(Regex("\\s+#?\\d{3,}$"), "")
            .replace(Regex("\\s+"), " ").trim(' ', '.', ',', '-', '/', ':', ';')
        while (true) s = s.replace(COMPANY, "").trim(' ', '.', ',').also { if (it == s) return finish(it) }
    }

    /** A well-known shop or service named in the user's own words. */
    fun brandIn(text: String): String? = BRANDS.firstOrNull { (p, _) -> p.containsMatchIn(text) }?.second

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

    /** Well-known names, including the company behind them when the bank writes that. First match wins. */
    private val BRANDS: List<Pair<Regex, String>> = listOf(
        "swiggy instamart|instamart" to "Swiggy Instamart", "swiggy|bundl tech" to "Swiggy", "zomato" to "Zomato",
        "blinkit|grofers|blink commerce" to "Blinkit", "zepto|kiranakart" to "Zepto", "bigbasket|big basket|innovative retail" to "BigBasket",
        "amazon pay|amazonpay" to "Amazon Pay", "amazon prime|prime video" to "Amazon Prime", "amazon|amzn" to "Amazon",
        "flipkart" to "Flipkart", "myntra" to "Myntra", "meesho|fashnear" to "Meesho", "nykaa" to "Nykaa", "ajio\\b" to "AJIO",
        "uber ?eats" to "Uber Eats", "uber\\b" to "Uber", "olacabs|ola cabs|ani technologies" to "Ola", "rapido|roppen" to "Rapido",
        "irctc" to "IRCTC", "makemytrip" to "MakeMyTrip", "redbus" to "redBus", "bookmyshow|bigtree ent" to "BookMyShow",
        "netflix" to "Netflix", "spotify" to "Spotify", "hotstar" to "Hotstar", "youtube" to "YouTube", "google play" to "Google Play",
        "apple\\.com|itunes" to "Apple", "airtel" to "Airtel", "reliance jio|jio\\b" to "Jio", "vodafone|vi prepaid" to "Vi",
        "d ?mart|avenue supermart" to "DMart", "starbucks" to "Starbucks", "mcdonald|hardcastle rest" to "McDonald's",
        "domino" to "Domino's", "decathlon" to "Decathlon", "ikea\\b" to "IKEA",
    ).map { (p, name) -> Regex("(?i)\\b($p)") to name }
}
