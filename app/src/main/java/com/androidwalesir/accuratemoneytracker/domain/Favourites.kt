package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Something bought again and again: one tap in the add sheet saves it. */
@Serializable
data class Favourite(
    val id: Long,
    /** Empty = the category's name. */
    val name: String,
    /** Empty = the category's icon. */
    val icon: String = "",
    val type: TransactionType = TransactionType.EXPENSE,
    /** Null: the amount differs every time, so only that is asked for. */
    val amountMinor: Long?,
    val currency: String,
    val accountId: Long,
    val categoryId: Long,
    val paymentMode: String? = null,
    /** [name] is a shop, not a note. */
    val shop: Boolean = false,
) {
    val note: String? get() = name.takeIf { it.isNotBlank() && !shop }
    val merchant: String? get() = name.takeIf { it.isNotBlank() && shop }
}

object Favourites {
    const val MAX = 12
    /** So often within [DAYS] days makes a suggestion. */
    const val OFTEN = 3
    const val DAYS = 30L

    /** [favourite] with how often it was entered lately. */
    data class Suggestion(val favourite: Favourite, val times: Int)

    private val json = Json { ignoreUnknownKeys = true }
    fun toJson(list: List<Favourite>): String = json.encodeToString(list)
    fun fromJson(s: String?): List<Favourite> = s?.let { runCatching { json.decodeFromString<List<Favourite>>(it) }.getOrNull() }.orEmpty()

    fun put(list: List<Favourite>, f: Favourite): List<Favourite> = when {
        f.id != 0L && list.any { it.id == f.id } -> list.map { if (it.id == f.id) f else it }
        list.size >= MAX -> list
        else -> list + f.copy(id = (list.maxOfOrNull { it.id } ?: 0L) + 1)
    }

    /** In the order of [ids]; whatever they don't name stays at the end. */
    fun ordered(list: List<Favourite>, ids: List<Long>): List<Favourite> = list.sortedBy { f -> ids.indexOf(f.id).let { if (it < 0) Int.MAX_VALUE else it } }

    /** The same thing for the same amount, entered at least [OFTEN] times and not a favourite yet. Bills that come by themselves need none. */
    fun often(rows: List<TransactionRow>, have: List<Favourite>, max: Int = 4): List<Suggestion> = rows
        .filter { it.tx.type == TransactionType.EXPENSE && it.tx.lendBorrowId == null && it.tx.recurringRuleId == null && it.tx.categoryId != null && nameOf(it).length <= 24 }
        .groupBy { listOf(nameOf(it).lowercase(), it.tx.amountMinor, it.tx.currency, it.tx.categoryId) }.values
        .filter { it.size >= OFTEN }
        .map { same ->
            val last = same.maxWith(compareBy({ it.tx.localDate }, { it.tx.dateTime }))
            val usual = same.groupingBy { it.tx.accountId to it.tx.paymentMode }.eachCount().maxBy { it.value }.key
            Suggestion(
                Favourite(
                    0, nameOf(last), iconFor(nameOf(last)), TransactionType.EXPENSE, last.tx.amountMinor, last.tx.currency, usual.first, last.tx.categoryId!!, usual.second,
                    shop = !last.tx.merchant.isNullOrBlank(),
                ),
                same.size,
            )
        }
        .filter { s -> have.none { h -> h.name.equals(s.favourite.name, ignoreCase = true) && h.categoryId == s.favourite.categoryId && (h.amountMinor == null || h.amountMinor == s.favourite.amountMinor) } }
        .sortedWith(compareByDescending<Suggestion> { it.times }.thenBy { it.favourite.name }).take(max)

    private fun nameOf(r: TransactionRow) = (r.tx.merchant?.takeIf { it.isNotBlank() } ?: r.tx.note).orEmpty().trim()

    fun firstDay(today: java.time.LocalDate): Int = DayKey.of(today.minusDays(DAYS - 1))

    /** A picture for everyday things; empty when no word is known (then the category's icon stands for it). */
    fun iconFor(name: String): String {
        val words = words(name)
        return ICONS.firstOrNull { (_, known) -> words.any { it in known } }?.first.orEmpty()
    }

    /** The built-in category (`nameResKey`) a name speaks of, or null. */
    fun categoryKey(name: String): String? = words(name).firstNotNullOfOrNull { w -> CategoryKeywords.byKey.entries.firstOrNull { w in it.value }?.key }

    private fun words(name: String) = name.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotEmpty() }

    private val ICONS = listOf(
        "☕" to setOf("tea", "chai", "chaha", "coffee", "kaapi", "चाय", "चहा", "कॉफी", "कॉफ़ी"),
        "🥛" to setOf("milk", "doodh", "dudh", "curd", "dahi", "दूध", "दही"),
        "🚌" to setOf("bus", "बस"),
        "🚇" to setOf("metro", "subway", "मेट्रो"),
        "🚆" to setOf("train", "local", "ट्रेन", "लोकल"),
        "🛺" to setOf("auto", "rickshaw", "riksha", "ऑटो", "रिक्षा", "रिक्शा"),
        "🚕" to setOf("cab", "taxi", "uber", "ola", "rapido", "टैक्सी", "टॅक्सी"),
        "⛽" to setOf("petrol", "diesel", "fuel", "cng", "पेट्रोल", "डीज़ल", "डिझेल"),
        "🅿️" to setOf("parking", "पार्किंग"),
        "🥪" to setOf("sandwich", "सैंडविच", "सँडविच"),
        "🍱" to setOf("lunch", "tiffin", "dabba", "thali", "canteen", "mess", "टिफिन", "टिफ़िन", "डबा", "डब्बा"),
        "🍽️" to setOf("dinner", "meal", "जेवण", "खाना"),
        "🍳" to setOf("breakfast", "egg", "eggs", "nashta", "nasta", "नाश्ता", "नाष्टा"),
        "🥟" to setOf("samosa", "momo", "momos", "kachori", "समोसा", "मोमो"),
        "🍔" to setOf("burger", "vadapav", "vada", "वडापाव"),
        "🍕" to setOf("pizza"),
        "🍞" to setOf("bread", "pav", "ब्रेड", "पाव"),
        "🍎" to setOf("fruit", "fruits", "फल", "फळे", "फळं"),
        "🥦" to setOf("vegetables", "veggies", "sabzi", "bhaji", "सब्ज़ी", "सब्जी", "भाजी"),
        "💧" to setOf("water", "पानी", "पाणी"),
        "🥤" to setOf("juice", "soda", "lassi", "जूस", "लस्सी"),
        "🍦" to setOf("icecream", "kulfi"),
        "📰" to setOf("newspaper", "paper", "अख़बार", "अखबार", "वर्तमानपत्र"),
        "🚬" to setOf("cigarette", "cigarettes", "sutta"),
        "💇" to setOf("haircut", "barber", "salon"),
        "🏋️" to setOf("gym"),
        "📱" to setOf("recharge", "रिचार्ज"),
        "💊" to setOf("medicine", "medicines", "दवा", "दवाई", "औषध"),
    )
}
