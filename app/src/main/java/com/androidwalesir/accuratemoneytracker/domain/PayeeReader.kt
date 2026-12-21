package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.detection.MerchantNames

/**
 * Who was paid, or who paid, in the user's own words: "groceries 900 from dmart", "paid 500 to Ramesh", "uber 240".
 * English and Hinglish. Rather nothing than a wrong name: the user can type it in the entry's box.
 */
object PayeeReader {
    private const val NAME = "((?:[\\p{L}][\\p{L}'&.-]*)(?:\\s+[\\p{L}][\\p{L}'&.-]*){0,2})"
    private val AT = Regex("(?i)\\b(?:at|from)\\s+(?:the\\s+|my\\s+)?$NAME")
    /** "train to Delhi" is no payment to Delhi. */
    private val TO = Regex("(?i)\\b(?:paid|pay|gave|given|give|sent|transferred|transfer)\\b.*?\\bto\\s+(?:the\\s+|my\\s+)?$NAME")
    private val KO = Regex("(?i)(?:^|\\s)$NAME\\s+ko\\s")
    private val ROUTE = Regex("(?i)\\bfrom\\s+\\p{L}+\\s+to\\b")
    private val STOP = (
        "home house work office school college airport station market bank cash card upi atm account wallet gpay phonepe paytm savings credit debit today yesterday tomorrow morning evening night " +
            "for on in by using with and via of to at from the a an my i me it this that last next now week month year aaj kal rs rupees inr salary friend friends someone some"
        ).split(" ").toSet()

    /** [accounts]: names of the user's accounts, so "from hdfc" isn't taken for a shop. */
    fun read(text: String, accounts: List<String> = emptyList()): String? {
        MerchantNames.brandIn(text)?.let { return it }
        val own = accounts.flatMap { it.lowercase().split(' ') }.toSet()
        val found = listOfNotNull(TO.find(text), AT.find(text).takeIf { !ROUTE.containsMatchIn(text) }, KO.find(text)).map { it.groupValues[1] }
        for (f in found) {
            val words = f.split(Regex("\\s+")).takeWhile { it.lowercase().trim('.', '\'') !in STOP }
            if (words.isEmpty() || words.first().lowercase() in own || words.joinToString("").count(Char::isLetter) < 2) continue
            return MerchantNames.tidy(words.joinToString(" "))
        }
        return null
    }
}
