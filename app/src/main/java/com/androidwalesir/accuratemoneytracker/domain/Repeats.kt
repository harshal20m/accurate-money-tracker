package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.SpendRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.Frequency
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringRuleEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.detection.MerchantNames
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** How often a payment comes. [gap]: days between two; [late]: days after which it counts as not paid. */
enum class Every(val frequency: Frequency, val interval: Int, internal val gap: IntRange, internal val least: Int, val perYear: Int, internal val late: Long) {
    WEEK(Frequency.WEEKLY, 1, 6..8, 5, 52, 4),
    MONTH(Frequency.MONTHLY, 1, 25..36, 3, 12, 10),
    QUARTER(Frequency.MONTHLY, 3, 82..99, 3, 4, 20),
    YEAR(Frequency.YEARLY, 1, 350..380, 2, 1, 30),
}

/** A payment that comes again and again, found in the entries. */
data class Repeat(
    /** Stays the same, for "Not a subscription". */
    val key: String,
    /** Empty: without words, named like its category. */
    val name: String,
    val shop: Boolean,
    val every: Every,
    val amountMinor: Long,
    val currency: String,
    /** The last payment in the base currency, if it has a rate. */
    val baseMinor: Long?,
    val last: LocalDate,
    val next: LocalDate,
    /** The entries, oldest first. */
    val ids: List<Long>,
    val categoryId: Long?,
    val accountId: Long,
    val paymentMode: String?,
    /** What it cost before the price went up, and the last day that was paid. */
    val before: Pair<Long, LocalDate>? = null,
    /** Rent, power, phone, milk: regular, but nobody calls it a subscription. */
    val bill: Boolean,
    /** Should have come by now. */
    val stopped: Boolean,
) {
    /** What a year costs at today's price, in the base currency. */
    val yearMinor: Long? get() = baseMinor?.let { it * every.perYear }
}

/**
 * Finds payments that repeat: the same shop or note, about the same amount, every week, month, three months or year.
 * It would rather miss one than call dinners a subscription.
 */
object Repeats {
    /** How far back to look; two yearly payments have to fit. */
    const val DAYS = 800L

    private val BILLS = setOf("bills", "rent", "utilities", "phone_internet", "emi_loans", "insurance", "education", "fees_charges")
    private val EVERYDAY = setOf("food", "transport", "shopping")

    fun key(name: String) = InsightsCalculator.merchantKey(name)

    private fun words(r: SpendRow): String? = (r.merchant?.trim()?.ifEmpty { null } ?: r.note?.trim()?.ifEmpty { null })?.takeIf { it.length <= 40 }

    private fun keyOf(r: SpendRow): String? = words(r)?.let(::key)
        // Without any words only a bill can be told apart: the rent, not one of many dinners.
        ?: r.categoryId?.takeIf { r.merchant.isNullOrBlank() && r.note.isNullOrBlank() && (r.categoryKey in BILLS || r.categoryKey == "subscriptions") }?.let { "category:$it" }

    fun find(rows: List<SpendRow>, today: LocalDate): List<Repeat> = rows.filter { it.localDate <= DayKey.of(today) }
        .groupBy { r -> keyOf(r)?.let { it to r.currency } }.filterKeys { it != null }.flatMap { (k, all) ->
            val sorted = all.sortedWith(compareBy({ it.localDate }, { it.id }))
            val (key, _) = k!!
            read(key, sorted, today)?.let { return@flatMap listOf(it) }
            // Two plans at one shop: each has its own price.
            sorted.groupBy { it.amountMinor }.filterValues { it.size < sorted.size }.mapNotNull { (minor, same) -> read("$key#$minor", same, today) }
        }.sortedByDescending { it.yearMinor ?: 0 }

    private fun read(key: String, rows: List<SpendRow>, today: LocalDate): Repeat? {
        if (rows.size < 2) return null
        val days = rows.map { DayKey.toDate(it.localDate) }
        val gaps = days.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b).toInt() }
        // One month may be missing (nobody writes down everything), but nothing may come in between.
        val every = Every.entries.firstOrNull { e -> rows.size >= e.least && gaps.count { it in e.gap } * 4 >= gaps.size * 3 && gaps.none { it < e.gap.first } } ?: return null
        val last = rows.last()
        val bill = isBill(last)
        val steps = rows.zipWithNext { a, b -> b.amountMinor.toDouble() / a.amountMinor.coerceAtLeast(1) }
        if (steps.any { it !in 0.5..2.0 }) return null
        // The power bill is another one every month. Anything else with a new amount each time is a habit, not a subscription.
        if (!bill && steps.count { abs(it - 1) <= SAME } * 3 < steps.size * 2) return null
        if (every == Every.WEEK && steps.any { abs(it - 1) > SAME }) return null

        val next = next(days, gaps, every)
        val raise = steps.indexOfLast { abs(it - 1) > SAME }.takeIf { it >= 0 && steps[it] > 1 && !bill }
        val before = raise?.takeIf { ChronoUnit.DAYS.between(days[it + 1], today) <= RAISE_DAYS }?.let { rows[it].amountMinor to days[it] }
        return Repeat(
            key, words(last).orEmpty(), last.merchant?.isNotBlank() == true, every, last.amountMinor, last.currency, last.baseAmountMinor, days.last(), next, rows.map { it.id },
            last.categoryId, last.accountId, last.paymentMode, before, bill, stopped = today.isAfter(next.plusDays(every.late)),
        )
    }

    private fun isBill(r: SpendRow): Boolean = when {
        r.categoryKey == "subscriptions" -> false
        words(r)?.let(MerchantNames::categoryKey) == "subscriptions" -> false
        else -> r.categoryKey in BILLS || r.topCategoryKey in EVERYDAY
    }

    private fun next(days: List<LocalDate>, gaps: List<Int>, every: Every): LocalDate {
        val last = days.last()
        // Prepaid plans last 28 days, so they come earlier every month.
        val prepaid = every == Every.MONTH && gaps.size >= 2 && gaps.takeLast(3).all { it <= 28 } && days.takeLast(3).map { it.dayOfMonth }.distinct().size > 1
        if (prepaid) return last.plusDays(28)
        val usual = days.takeLast(6).groupingBy { it.dayOfMonth }.eachCount().maxWith(compareBy({ it.value }, { -abs(it.key - last.dayOfMonth) })).key
        // The 31st paid on the 1st: going by the 31st would skip a month.
        val anchor = if (every == Every.WEEK) null else usual.takeIf { abs(it - last.dayOfMonth) <= 7 } ?: last.dayOfMonth
        return Recurrence.next(last, every.frequency, every.interval, anchor)
    }

    /** A picture for services people subscribe to; empty when none fits. */
    fun iconFor(name: String): String = key(name).let { n -> ICONS.firstOrNull { (_, words) -> words.containsMatchIn(n) }?.first.orEmpty() }

    private val ICONS = listOf(
        "🎬" to "netflix|prime|hotstar|disney|zee5|sony ?liv|jio ?cinema|movie|hulu|hbo|crunchyroll",
        "🎵" to "spotify|music|gaana|saavn|wynk|audible|kuku",
        "▶️" to "youtube",
        "☁️" to "cloud|google one|drive|dropbox|storage|onedrive|hosting|domain",
        "📰" to "news|times|hindu|magazine|newspaper|paper|kindle|medium",
        "🏋️" to "gym|cult|fitness|yoga",
        "🤖" to "chatgpt|openai|claude|gemini|copilot|\\bai\\b",
        "🎮" to "game|xbox|playstation|steam|nintendo",
        "💼" to "linkedin|microsoft|office|adobe|canva|notion|zoom",
        "🛡️" to "vpn|antivirus|insurance|lic\\b",
    ).map { (icon, words) -> icon to Regex(words) }

    /** The rule that already looks after [r]. */
    fun ruleFor(r: Repeat, rules: List<RecurringRuleEntity>): RecurringRuleEntity? = rules.firstOrNull {
        it.isActive && it.type == TransactionType.EXPENSE && it.currency == r.currency && (
            (it.merchant ?: it.note)?.let(::key) == r.key.substringBefore('#') && (!r.key.contains('#') || it.amountMinor == r.amountMinor) ||
                r.name.isEmpty() && it.merchant == null && it.note == null && it.categoryId == r.categoryId
            )
    }

    private const val SAME = 0.02
    private const val RAISE_DAYS = 200L
}
