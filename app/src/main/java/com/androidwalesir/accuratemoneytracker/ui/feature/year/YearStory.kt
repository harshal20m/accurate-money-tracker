package com.androidwalesir.accuratemoneytracker.ui.feature.year

import android.content.res.Resources
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.domain.InsightsCalculator
import com.androidwalesir.accuratemoneytracker.domain.YearReview
import com.androidwalesir.accuratemoneytracker.ui.Formatting
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sqrt

/** What the shared picture may tell; both are off unless the user switches them on. */
data class ShareOptions(val amounts: Boolean = false, val shop: Boolean = false)

/** The year's figures and all words of the story, ready to be drawn. */
class YearStory(private val r: YearReview, private val categories: Map<Long, CategoryEntity>, private val res: Resources, private val f: Formatting, private val base: CurrencyCode) {
    class Bar(val month: Int, val short: String, val minor: Long)
    class Ball(val name: String, val icon: String, val color: Int, val minor: Long, val share: String)

    private fun monthName(m: Int, pattern: String = "LLLL") = DateTimeFormatter.ofPattern(pattern, f.locale).format(Month.of(m))
    private fun dayName(d: LocalDate) = DateTimeFormatter.ofPattern("d MMMM", f.locale).format(d)
    fun money(minor: Long): String = f.money.formatWhole(Money(minor, base))

    val year = r.year
    val climate = Climate.of(f.locale.country)
    val symbol = base.symbol(f.locale).let { it.firstOrNull { c -> c.category == CharCategory.CURRENCY_SYMBOL }?.toString() ?: it }
    val months = r.months.map { Bar(it.month, monthName(it.month, "LLL").uppercase(f.locale), it.spentMinor) }

    val above = res.getString(R.string.year_above)
    val below = res.getString(R.string.year_below)
    val counts = res.getQuantityString(R.plurals.year_entries, r.entries, r.entries) + " · " + res.getQuantityString(R.plurals.year_months, months.size, months.size) + " · " + res.getString(R.string.year_one_story)
    val leftOut = if (r.unconverted > 0) res.getQuantityString(R.plurals.year_left_out, r.unconverted, r.unconverted) else ""
    val spentLabel = res.getString(R.string.year_spent)
    val dearest = r.dearest?.let { monthName(it.month) + ": " + money(it.spentMinor) }.orEmpty()
    val dearestHint = res.getString(R.string.year_dearest)

    val whereA = res.getString(R.string.year_where_a)
    val whereB = res.getString(R.string.year_where_b)
    val wentTo = res.getString(R.string.year_went_to)
    fun inYear(amount: String) = res.getString(R.string.year_in_the_year, amount)
    private fun category(id: Long?) = id?.let { categories[it] }
    private fun nameOf(id: Long?) = category(id)?.let { categoryName(it, res) } ?: res.getString(R.string.tx_uncategorized)

    /** Smallest first, as they fall; the last one is the biggest single category. */
    val balls: List<Ball> = run {
        val shown = if (r.categories.size > MOST) r.categories.take(MOST - 1) else r.categories
        val rest = r.categories.drop(shown.size).sumOf { it.second }
        val all = shown.map { (id, v) -> Ball(nameOf(id), category(id)?.icon ?: "❔", category(id)?.color ?: GREY, v, InsightsCalculator.share(v, r.spentMinor)) }
        val others = if (rest > 0) listOf(Ball(res.getString(R.string.insights_other), "📦", GREY, rest, InsightsCalculator.share(rest, r.spentMinor))) else emptyList()
        (all.drop(1) + others).sortedBy { it.minor } + all.first()
    }
    val fall = Fall(balls.map { (it.minor.toDouble() / r.spentMinor).toFloat() })

    private val big = r.biggestDay ?: YearReview.Day(LocalDate.of(year, 1, 1), 0, null)
    /** Leaves from the first day of the year to the dearest one. */
    val leaves: List<Pair<String, String>> = run {
        val first = LocalDate.of(year, 1, 1); val days = ChronoUnit.DAYS.between(first, big.date).toInt(); val n = min(30, days + 1)
        List(n) { i -> first.plusDays(if (n == 1) days.toLong() else (days.toLong() * i / (n - 1))) }.map { monthName(it.monthValue, "LLL").uppercase(f.locale) to it.dayOfMonth.toString() }
    }
    val dayLabel = res.getString(R.string.year_biggest_day)
    val dayAmount = money(big.minor)
    val dayIcon = category(big.categoryId)?.icon ?: "💸"
    val dayHint = res.getString(R.string.year_one_day, nameOf(big.categoryId))

    val shop = r.shop?.let { it.copy(name = if (it.name.length > 26) it.name.take(25).trim() + "…" else it.name) }
    val shopLabel = res.getString(R.string.year_shop)
    val visits = shop?.let { res.getQuantityString(R.plurals.year_visits, it.visits) }.orEmpty()
    val shopJoke = res.getString(R.string.year_shop_joke)

    val keptMinor = r.keptMinor
    val keptLabel = res.getString(R.string.year_kept)
    private val share = InsightsCalculator.share(r.keptMinor.coerceAtLeast(0), r.earnedMinor)
    val keptShare = res.getString(R.string.year_kept_share, share)
    val best = r.bestMonth?.let { res.getString(R.string.year_best_month, monthName(it.month)) }.orEmpty()
    val bestHint = r.bestMonth?.let { res.getString(R.string.year_best_hint, money(it.keptMinor)) }.orEmpty()

    val my = res.getString(R.string.year_my)
    val app = res.getString(R.string.app_name)

    /** Pages without anything to tell are left out: no favourite shop, or nothing kept. */
    val scenes = YearScene.entries.filter { (it != YearScene.SHOP || shop != null) && (it != YearScene.KEPT || keptMinor > 0) }

    /** Label, text and colour of each line on the card. */
    fun rows(o: ShareOptions): List<Triple<String, String, Int>> = buildList {
        val first = balls.last()
        add(Triple(res.getString(R.string.year_top_category), if (o.amounts) first.name + " · " + money(first.minor) else first.name + " · " + first.share, 0x2C8D3A))
        add(Triple(res.getString(R.string.year_card_day), dayName(big.date) + if (o.amounts) " · " + money(big.minor) else "", 0xFF4D5E))
        r.bestMonth?.let { add(Triple(res.getString(R.string.year_best), monthName(it.month) + if (o.amounts) " · " + money(it.keptMinor) else "", 0x8A55F0)) }
        if (keptMinor > 0) add(Triple(res.getString(R.string.year_card_kept), if (o.amounts) money(keptMinor) else res.getString(R.string.year_kept_of_mine, share), 0xC47A08))
        if (o.shop && shop != null) add(Triple(res.getString(R.string.year_top_shop), shop.name, 0x1F7A74))
    }

    /** What a screen reader says on each page. */
    fun describe(scene: YearScene, o: ShareOptions): String = when (scene) {
        YearScene.START -> "$above $year $below. $counts. $leftOut"
        YearScene.YEAR -> "$spentLabel ${money(r.spentMinor)}. $dearest, $dearestHint"
        YearScene.WHERE -> "$wentTo " + balls.reversed().joinToString { "${it.name} ${it.share}" }
        YearScene.DAY -> "$dayLabel: ${dayName(big.date)}. $dayAmount $dayHint"
        YearScene.SHOP -> "$shopLabel: ${shop?.name}. ${shop?.visits} $visits"
        YearScene.KEPT -> "$keptLabel ${money(keptMinor)}. $keptShare. $best. $bestHint"
        YearScene.SHARE -> rows(o).joinToString(". ") { "${it.first}: ${it.second}" }
    }

    /** The emojis that move, to be read before the story starts. */
    val emojis = listOf("💸", "🤩", "😍", "🏆", "🥳", dayIcon) + balls.map { it.icon }

    private companion object { const val MOST = 8; const val GREY = 0xFF8D7B93.toInt() }
}

/**
 * The categories as balls that fall onto each other, worked out once, so any moment can be drawn. [shares] add up to 1;
 * the last one is the biggest and comes last.
 */
class Fall(shares: List<Float>) {
    val radius = FloatArray(shares.size) { (186f * sqrt(shares[it].coerceAtLeast(.035f))).coerceAtMost(150f) }
    private val n = shares.size
    private val log = FloatArray(FRAMES * n * 3)

    fun x(t: Float, i: Int) = log[at(t, i)]
    fun y(t: Float, i: Int) = log[at(t, i) + 1]
    fun turn(t: Float, i: Int) = log[at(t, i) + 2]
    private fun at(t: Float, i: Int) = ((t * 60).toInt().coerceIn(0, FRAMES - 1) * n + i) * 3

    init {
        val start = floatArrayOf(90f, 300f, 180f, 330f, 70f, 290f, 120f)
        val x = DoubleArray(n) { if (it == n - 1) 215.0 else start[it % 7].toDouble() }; val y = DoubleArray(n) { -150.0 }; val px = x.copyOf(); val py = y.copyOf(); val turn = DoubleArray(n)
        val from = DoubleArray(n) { if (it == n - 1) 2.5 else .15 + it * .24 }
        val steps = 6; val dt = 1.0 / 60 / steps
        for (frame in 0 until FRAMES) {
            repeat(steps) { s ->
                val now = frame / 60.0 + s * dt; val on = (0 until n).filter { now >= from[it] }
                for (i in on) { val vx = (x[i] - px[i]) * .9994; val vy = (y[i] - py[i]) * .9994; px[i] = x[i]; py[i] = y[i]; x[i] += vx; y[i] += vy + 2300 * dt * dt }
                repeat(4) { round ->
                    for (a in on.indices) for (b in a + 1 until on.size) {
                        val i = on[a]; val j = on[b]; val dx = x[j] - x[i]; val dy = y[j] - y[i]; val d = hypot(dx, dy).coerceAtLeast(.01); val over = radius[i] + radius[j] + 3 - d
                        if (over > 0) { val mi = radius[i] * radius[i]; val mj = radius[j] * radius[j]; val k = over / d / (mi + mj) * .5; x[i] -= dx * k * mj; y[i] -= dy * k * mj; x[j] += dx * k * mi; y[j] += dy * k * mi }
                    }
                    for (i in on) {
                        x[i] = x[i].coerceIn(radius[i] + 6.0, 394.0 - radius[i])
                        if (y[i] > FLOOR - radius[i]) { val v = y[i] - py[i]; y[i] = FLOOR - radius[i]; if (round == 0) { py[i] = y[i] + v * .42; px[i] += (x[i] - px[i]) * .01 } }
                    }
                }
            }
            for (i in 0 until n) { turn[i] += (x[i] - px[i]) * steps / radius[i] * .5; val k = (frame * n + i) * 3; log[k] = x[i].toFloat(); log[k + 1] = y[i].toFloat(); log[k + 2] = turn[i].toFloat() }
        }
    }

    private companion object { const val FRAMES = 480; const val FLOOR = 860.0 }
}
