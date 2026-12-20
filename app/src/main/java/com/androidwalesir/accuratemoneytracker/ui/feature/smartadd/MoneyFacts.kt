package com.androidwalesir.accuratemoneytracker.ui.feature.smartadd

import com.androidwalesir.accuratemoneytracker.core.locale.RegionDefaults
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.core.time.Periods
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.BudgetRepository
import com.androidwalesir.accuratemoneytracker.data.repo.LendRepository
import com.androidwalesir.accuratemoneytracker.data.repo.RecurringRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.domain.LoanMath
import com.androidwalesir.accuratemoneytracker.domain.MoneyMath
import com.androidwalesir.accuratemoneytracker.domain.MoneyQuestions.Kind
import com.androidwalesir.accuratemoneytracker.domain.MoneyQuestions.Question
import com.androidwalesir.accuratemoneytracker.domain.SmallTalk
import com.androidwalesir.accuratemoneytracker.importer.Amounts
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** What a fact is about: a category, or a shop or word from the notes (no icon). */
data class About(val name: String, val icon: String? = null, /** Built-in category, for its tips. */ val key: String? = null)

/** One thing looked up in the database, shown as a sentence. */
sealed interface Fact {
    data class Compare(val about: About?, val now: Money, val before: Money, val week: Boolean) : Fact
    data class Grew(val about: About, val by: Money) : Fact
    data class Top(val items: List<Pair<About, Money>>, val total: Money, val period: SmallTalk.Period) : Fact
    data class Biggest(val rows: List<TransactionRow>, val about: About?, val period: SmallTalk.Period?, val smallest: Boolean = false) : Fact
    data class Average(val about: About?, val perMonth: Money, val months: Int) : Fact
    data class LastTime(val row: TransactionRow, val about: About?) : Fact
    data class Never(val about: About) : Fact
    data class BudgetLeft(val about: About?, val limit: Money, val left: Money, val days: Int) : Fact
    data class Bills(val items: List<Triple<String, Money, LocalDate>>) : Fact
    data class Loans(val items: List<Pair<String, Money>>) : Fact
    data class Have(val totals: List<Money>) : Fact
    /** [left]: what would remain of the monthly budget, or of the money in all accounts. */
    data class Afford(val amount: Money, val left: Money, val budget: Boolean) : Fact
    /**
     * A saving tip for a category, written by us: the 0.8B model's own were useless or worse ("drink less water",
     * "pay the bill with a credit card").
     */
    data class Tip(val key: String?, val variant: Int) : Fact
    data class Nothing(val kind: Kind) : Fact
}

/** Looks up what a question asks for. Everything is computed here, so an answer is never a model's guess. */
class MoneyFacts @Inject constructor(
    private val transactions: TransactionRepository,
    private val accounts: AccountRepository,
    private val budgets: BudgetRepository,
    private val recurring: RecurringRepository,
    private val lending: LendRepository,
    private val prefs: UserPrefsRepository,
    private val clock: Clock,
) {
    /** Category names as shown, and how a word finds its category. */
    class Categories(val all: List<CategoryEntity>, val names: Map<Long, String>, val find: (String) -> CategoryEntity?) {
        private val byId = all.associateBy { it.id }
        fun topOf(tx: TransactionEntity): Long? = tx.categoryId?.let { byId[it]?.parentId ?: it }
        fun about(id: Long?): About? = byId[id]?.let { About(names[it.id] ?: it.name, it.icon, it.nameResKey ?: byId[it.parentId]?.nameResKey) }
        fun covers(c: CategoryEntity, tx: TransactionEntity) = tx.categoryId == c.id || byId[tx.categoryId]?.parentId == c.id
    }

    private class Scope(val about: About?, val matches: (TransactionEntity) -> Boolean)

    suspend fun answer(q: Question, cats: Categories): List<Fact> {
        val p = prefs.prefs.first()
        val base = p.baseCurrency ?: return listOf(Fact.Nothing(q.kind))
        val today = LocalDate.now(clock)
        val history = expenses(today.minusDays(HISTORY_DAYS), today)
        val scope = scope(q.words, history, cats)
        // Asked about something that isn't in the entries at all: say that instead of answering about everything.
        val unknown = if (scope.about != null) null else q.on ?: q.words.lastOrNull().takeIf { q.kind == Kind.LAST_TIME }
        if (unknown != null && q.kind in ABOUT_SOMETHING) return listOf(Fact.Never(About(unknown)))
        val rows = history.filter { scope.matches(it.tx) }
        fun money(minor: Long) = Money(minor, base)
        val facts: List<Fact> = when (q.kind) {
            Kind.COMPARE -> compare(q, rows, scope.about, cats, base)
            Kind.BIGGEST -> biggest(rows, scope.about, q.period ?: SmallTalk.Period.ThisMonth, if (q.many) BIGGEST else 1)
            Kind.MOST -> (q.period ?: SmallTalk.Period.ThisMonth).let { if (q.shops) shops(rows, it, base) else top(rows, it, cats, base) }
            Kind.AVERAGE -> listOfNotNull(average(rows, history, scope.about, base))
            Kind.LAST_TIME -> listOfNotNull(rows.lastOrNull()?.let { Fact.LastTime(it, scope.about) })
            Kind.BUDGET -> budgetsLeft(today, cats, base, q.words.firstNotNullOfOrNull(cats.find)?.id)
            Kind.BILLS -> listOfNotNull(bills(today, cats))
            Kind.LOANS -> listOfNotNull(loans())
            Kind.AFFORD -> {
                val have = have(base)
                val amount = q.amount?.let { runCatching { Money(Amounts.toMinor(it, base.minorUnits), base) }.getOrNull() }
                val budget = budgetsLeft(today, cats, base, null).filterIsInstance<Fact.BudgetLeft>().filter { it.about == null }
                val inBase = have?.totals?.firstOrNull { it.currency == base }
                val source = budget.firstOrNull()?.left ?: inBase
                val fits = if (amount != null && source != null) Fact.Afford(amount, money(Math.subtractExact(source.minor, amount.minor)), budget.isNotEmpty()) else null
                listOfNotNull(fits) + budget + listOfNotNull(have, bills(today, cats))
            }
            Kind.ADVICE -> compare(q, rows, scope.about, cats, base) + (if (scope.about == null) top(rows, SmallTalk.Period.ThisMonth, cats, base) else emptyList()) +
                biggest(rows, scope.about, SmallTalk.Period.ThisMonth, 1)
            Kind.OVERVIEW -> overview(cats)
        }
        if (facts.isEmpty() && q.kind != Kind.ADVICE) return listOf(Fact.Nothing(q.kind))
        if (q.kind != Kind.ADVICE) return facts
        val about = scope.about ?: facts.filterIsInstance<Fact.Grew>().firstOrNull()?.about ?: facts.filterIsInstance<Fact.Top>().firstOrNull()?.items?.firstOrNull()?.first
        return facts + Fact.Tip(about?.key, (clock.millis() / 1000 % 1000).toInt())
    }

    /** The state of things in a few facts. No loans: they hold other people's names, and this may go to an online model. */
    suspend fun overview(cats: Categories): List<Fact> {
        val base = prefs.prefs.first().baseCurrency ?: return emptyList()
        val today = LocalDate.now(clock)
        val rows = expenses(today.minusDays(HISTORY_DAYS), today)
        val all = Question(Kind.OVERVIEW, null, emptyList())
        return compare(all, rows, null, cats, base) + top(rows, SmallTalk.Period.ThisMonth, cats, base) + biggest(rows, null, SmallTalk.Period.ThisMonth, 1) +
            budgetsLeft(today, cats, base, null) + listOfNotNull(average(rows, rows, null, base), have(base), bills(today, cats))
    }

    /** Like the calendar totals: no transfers, no loan payments. Oldest first. */
    private suspend fun expenses(from: LocalDate, to: LocalDate) =
        transactions.rowsBetween(from, to).filter { it.tx.type == TransactionType.EXPENSE && it.tx.lendBorrowId == null }

    private fun scope(words: List<String>, rows: List<TransactionRow>, cats: Categories): Scope {
        words.firstNotNullOfOrNull(cats.find)?.let { c -> return Scope(cats.about(c.id)) { cats.covers(c, it) } }
        fun has(tx: TransactionEntity, w: String) = listOfNotNull(tx.merchant, tx.note).any { it.contains(w, ignoreCase = true) }
        val word = words.firstOrNull { w -> rows.any { has(it.tx, w) } } ?: return Scope(null) { true }
        return Scope(About(word)) { has(it, word) }
    }

    internal suspend fun range(period: SmallTalk.Period): DateRange {
        val p = prefs.prefs.first()
        val today = LocalDate.now(clock)
        val week = Periods.weekContaining(today, p.firstDayOfWeek ?: RegionDefaults.firstDayOfWeekFor(p.region.ifEmpty { "US" }))
        val month = Periods.monthContaining(today, p.monthStartDay)
        return when (period) {
            SmallTalk.Period.Today -> DateRange(today, today)
            SmallTalk.Period.Yesterday -> today.minusDays(1).let { DateRange(it, it) }
            SmallTalk.Period.ThisWeek -> week
            SmallTalk.Period.LastWeek -> DateRange(week.start.minusDays(7), week.start.minusDays(1))
            SmallTalk.Period.ThisMonth -> month
            SmallTalk.Period.LastMonth -> Periods.monthContaining(month.start.minusDays(1), p.monthStartDay)
            SmallTalk.Period.ThisYear -> DateRange(today.withDayOfYear(1), today)
            is SmallTalk.Period.LastDays -> DateRange(today.minusDays(period.days - 1L), today)
            is SmallTalk.Period.Month -> Periods.namedMonth(period.month, today, p.monthStartDay)
        }
    }

    private fun List<TransactionRow>.within(r: DateRange) = filter { it.tx.localDate in r.startKey..r.endKey }

    private suspend fun compare(q: Question, rows: List<TransactionRow>, about: About?, cats: Categories, base: CurrencyCode): List<Fact> {
        val week = q.period == SmallTalk.Period.ThisWeek || q.period == SmallTalk.Period.LastWeek
        val current = range(if (week) SmallTalk.Period.ThisWeek else SmallTalk.Period.ThisMonth)
        val (a, b) = MoneyMath.sameSpan(current, range(if (week) SmallTalk.Period.LastWeek else SmallTalk.Period.LastMonth), LocalDate.now(clock))
        val now = rows.within(a).map { it.tx }
        val before = rows.within(b).map { it.tx }
        if (now.isEmpty() && before.isEmpty()) return emptyList()
        val grew = if (about == null && before.isNotEmpty()) MoneyMath.grewMost(now, before, cats::topOf)?.let { (id, by) -> cats.about(id)?.let { Fact.Grew(it, Money(by, base)) } } else null
        return listOfNotNull(Fact.Compare(about, Money(MoneyMath.sum(now), base), Money(MoneyMath.sum(before), base), week), grew)
    }

    private suspend fun top(rows: List<TransactionRow>, period: SmallTalk.Period, cats: Categories, base: CurrencyCode): List<Fact> {
        val tx = rows.within(range(period)).map { it.tx }
        val items = MoneyMath.top(tx, cats::topOf).mapNotNull { (id, sum) -> cats.about(id)?.let { it to Money(sum, base) } }.take(TOP)
        return if (items.isEmpty()) emptyList() else listOf(Fact.Top(items, Money(MoneyMath.sum(tx), base), period))
    }

    private suspend fun shops(rows: List<TransactionRow>, period: SmallTalk.Period, base: CurrencyCode): List<Fact> {
        val tx = rows.within(range(period)).map { it.tx }
        val items = MoneyMath.top(tx) { it.merchant?.ifBlank { null } }.take(TOP).map { (name, sum) -> About(name, "🏪") to Money(sum, base) }
        return if (items.isEmpty()) emptyList() else listOf(Fact.Top(items, Money(MoneyMath.sum(tx), base), period))
    }

    private suspend fun biggest(rows: List<TransactionRow>, about: About?, period: SmallTalk.Period, n: Int): List<Fact> =
        rows.within(range(period)).filter { it.tx.baseAmountMinor != null }.sortedByDescending { it.tx.baseAmountMinor }.take(n)
            .let { if (it.isEmpty()) emptyList() else listOf(Fact.Biggest(it, about, period)) }

    private suspend fun average(rows: List<TransactionRow>, all: List<TransactionRow>, about: About?, base: CurrencyCode): Fact? {
        // Only months in which the app was in use; the first one is usually incomplete but better than nothing.
        val months = MoneyMath.monthsBefore(LocalDate.now(clock), prefs.prefs.first().monthStartDay, AVERAGE_MONTHS).filter { all.within(it).isNotEmpty() }
        if (months.isEmpty()) return null
        val sum = months.sumOf { m -> MoneyMath.sum(rows.within(m).map { it.tx }) }
        return Fact.Average(about, Money(sum / months.size, base), months.size)
    }

    private suspend fun budgetsLeft(today: LocalDate, cats: Categories, base: CurrencyCode, category: Long?): List<Fact> =
        budgets.statusesNow().filter { category == null || it.budget.categoryId == category }.sortedBy { it.budget.categoryId != null }.take(BUDGETS).map {
            Fact.BudgetLeft(cats.about(it.budget.categoryId), Money(it.limitMinor, base), Money(it.remainingMinor, base), (ChronoUnit.DAYS.between(today, it.range.endInclusive) + 1).toInt())
        }

    private suspend fun bills(today: LocalDate, cats: Categories): Fact? = recurring.observeAll().first()
        .filter { it.isActive && it.type == TransactionType.EXPENSE && it.nextDueLocalDate <= DayKey.of(today.plusDays(BILL_DAYS)) }.sortedBy { it.nextDueLocalDate }.take(BILLS)
        .map { Triple(it.merchant?.ifBlank { null } ?: it.note?.ifBlank { null } ?: cats.about(it.categoryId)?.name ?: "?", Money(it.amountMinor, CurrencyCode(it.currency)), DayKey.toDate(it.nextDueLocalDate)) }
        .ifEmpty { null }?.let(Fact::Bills)

    private suspend fun loans(): Fact? = LoanMath.balances(lending.observeLoans().first())
        .flatMap { b -> b.byCurrency.map { (c, minor) -> b.name to Money(minor, CurrencyCode(c)) } }.ifEmpty { null }?.let(Fact::Loans)

    private suspend fun have(base: CurrencyCode): Fact.Have? = accounts.observeWithBalances().first().groupBy { it.account.currency }.toList()
        .sortedBy { (c, _) -> if (c == base.code) "" else c }.map { (c, l) -> Money(l.sumOf { it.balanceMinor }, CurrencyCode(c)) }.ifEmpty { null }?.let(Fact::Have)

    private companion object {
        val ABOUT_SOMETHING = setOf(Kind.COMPARE, Kind.BIGGEST, Kind.AVERAGE, Kind.LAST_TIME)
        const val HISTORY_DAYS = 400L
        const val BIGGEST = 3
        const val TOP = 4
        const val AVERAGE_MONTHS = 3
        const val BUDGETS = 4
        const val BILLS = 5
        const val BILL_DAYS = 30L
    }
}

/** A fact in plain English for an AI model. The screen has its own, translatable wording. */
internal fun Fact.forAi(): String {
    fun m(x: Money) = x.toMajor().stripTrailingZeros().toPlainString() + " " + x.currency.code
    fun abs(x: Money) = Money(Math.abs(x.minor), x.currency)
    fun on(a: About?) = a?.let { " on ${it.name}" }.orEmpty()
    fun title(r: TransactionRow) = r.tx.merchant ?: r.tx.note ?: r.categoryName ?: "an entry"
    fun day(d: LocalDate) = "${d.dayOfMonth} ${d.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)}"
    // Said outright, because models judge it wrongly from the figures ("a comfortable cushion"). No amount per day:
    // they took it for the amount that's left.
    fun used(limit: Money, left: Money): String {
        if (limit.minor <= 0 || left.minor <= 0) return ""
        val nearly = if (left.minor * 5 < limit.minor) ", so it is nearly used up" else ""
        return " ${(limit.minor - left.minor) * 100 / limit.minor}% is used$nearly."
    }
    return when (this) {
        is Fact.Compare -> {
            val diff = Money(now.minor - before.minor, now.currency)
            val unit = if (week) "week" else "month"
            val verdict = if (diff.minor == 0L) "the same" else "${m(abs(diff))} ${if (diff.minor > 0) "more" else "less"}"
            "You spent $verdict${on(about)} ${if (diff.minor == 0L) "as" else "than"} in the same days last $unit: ${m(now)} this $unit so far, ${m(before)} last $unit."
        }
        is Fact.Grew -> "${about.name} grew most: ${m(by)} more."
        is Fact.Top -> "Most money went to: " + items.joinToString(", ") { "${it.first.name} ${m(it.second)}" } + "."
        is Fact.Biggest -> "${if (smallest) "Smallest" else "Biggest"} ${if (rows.size == 1) "expense" else "expenses"}${on(about)}: " + rows.joinToString(", ") { "${title(it)} ${m(Money(it.tx.amountMinor, CurrencyCode(it.tx.currency)))} on ${day(DayKey.toDate(it.tx.localDate))}" } + "."
        is Fact.Average -> "Average per month${on(about)}: ${m(perMonth)}."
        is Fact.LastTime -> "Last time${on(about)}: ${day(DayKey.toDate(row.tx.localDate))}, ${title(row)}, ${m(Money(row.tx.amountMinor, CurrencyCode(row.tx.currency)))}."
        is Fact.Never -> "No entries about ${about.name}."
        is Fact.BudgetLeft -> "Budget${about?.let { " for ${it.name}" }.orEmpty()}: ${m(limit)}, " + (if (left.minor >= 0) "${m(left)} left for $days days." else "over by ${m(abs(left))}, $days days to go.") + used(limit, left)
        is Fact.Bills -> "Bills coming up: " + items.joinToString(", ") { "${it.first} ${m(it.second)} on ${day(it.third)}" } + "."
        is Fact.Loans -> items.joinToString(" ") { (n, x) -> if (x.minor > 0) "$n owes the user ${m(x)}." else "The user owes $n ${m(abs(x))}." }
        is Fact.Have -> "Money in all accounts: ${totals.joinToString(" and ") { m(it) }}."
        is Fact.Afford -> (if (budget) "what is left of the budget" else "the money in all accounts").let { source ->
            if (left.minor >= 0) "Yes, ${m(amount)} fits into $source. ${m(left)} would be left after it." else "No, ${m(amount)} does not fit into $source. It is ${m(abs(left))} too much."
        }
        is Fact.Tip -> ""
        is Fact.Nothing -> "No entries for that yet."
    }
}
