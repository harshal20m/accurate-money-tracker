package com.androidwalesir.accuratemoneytracker.work

import com.androidwalesir.accuratemoneytracker.core.locale.localizedDate
import com.androidwalesir.accuratemoneytracker.ui.inAppLanguage
import com.androidwalesir.accuratemoneytracker.domain.LoanReminders
import com.androidwalesir.accuratemoneytracker.domain.Notices
import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import com.androidwalesir.accuratemoneytracker.AppActivity
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.money.MoneyFormatter
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.core.time.Periods
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefs
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.BudgetRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.RecurringRepository
import com.androidwalesir.accuratemoneytracker.data.repo.Reminder
import com.androidwalesir.accuratemoneytracker.data.repo.StatsFilter
import com.androidwalesir.accuratemoneytracker.data.repo.StatsRepository
import com.androidwalesir.accuratemoneytracker.domain.BudgetMath
import com.androidwalesir.accuratemoneytracker.domain.InsightsCalculator
import com.androidwalesir.accuratemoneytracker.notification.Notifications
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import com.androidwalesir.accuratemoneytracker.ui.formattingLocale
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.LocalDate
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** The work the background workers do: recurring entries, budget alerts and period summaries. */
@Singleton
class BackgroundTasks @Inject constructor(
    @ApplicationContext private val app: Context,
    private val prefs: UserPrefsRepository,
    private val recurring: RecurringRepository,
    private val budgets: BudgetRepository,
    private val categories: CategoryRepository,
    private val stats: StatsRepository,
    private val lending: com.androidwalesir.accuratemoneytracker.data.repo.LendRepository,
    private val habits: com.androidwalesir.accuratemoneytracker.data.repo.HabitRepository,
    private val detections: com.androidwalesir.accuratemoneytracker.detection.DetectionRepository,
    private val accounts: com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository,
    private val clock: Clock,
) {
    /** A context in the app's chosen language (AppCompat per-app locales don't reach workers on API 29–32). */
    private fun localized(): Context = app.inAppLanguage()

    private fun formatter(ctx: Context, p: UserPrefs) =
        MoneyFormatter(formattingLocale(ctx.resources.configuration.locales[0] ?: Locale.getDefault(), p.region))

    suspend fun runDaily() {
        val p = prefs.prefs.first()
        val base = p.baseCurrency ?: return
        if (!p.onboardingDone) return
        val bills = recurring.processDue(base)
        // They stay behind the bell until they're entered.
        prefs.addRemindedBills(bills.map { "${it.rule.id}:${DayKey.of(it.date)}" }.toSet(), DayKey.of(LocalDate.now(clock).minusDays(Notices.BILL_DAYS)))
        postReminders(bills, p)
        checkBudgets()
        if (p.reportSummaryEnabled) sendSummaries(p, base)
        lending.syncAll()
        remindLoans(p)
        remindCards(p)
        remindBefore(p)
        detections.cleanUp()
        com.androidwalesir.accuratemoneytracker.widget.Widgets.draw(app)
    }

    /** A card's bill three days before it's due, on the day, and once when it's late. */
    suspend fun remindCards(p: UserPrefs) {
        val today = LocalDate.now(clock)
        val due = Notices.cards(accounts.observeCardBills().first().values, today)
        val sent = prefs.sentCardReminders()
        val ctx = localized()
        val f = formatter(ctx, p)
        val locale = formattingLocale(ctx.resources.configuration.locales[0] ?: Locale.getDefault(), p.region)
        for (n in due.filter { it.key !in sent }) {
            val b = n.bill
            val days = b.daysLeft(today)?.toInt() ?: continue
            val title = when { days > 0 -> ctx.resources.getQuantityString(R.plurals.card_notice_in, days, days); days == 0 -> ctx.getString(R.string.card_notice_today); else -> ctx.getString(R.string.card_notice_late) }
            val text = ctx.getString(R.string.card_notice_text, b.account.name, f.format(Money(b.leftMinor, CurrencyCode(b.account.currency))), com.androidwalesir.accuratemoneytracker.ui.feature.accounts.dayAndMonth(b.due ?: continue, locale))
            val id = Notifications.cardId(b.account.id)
            Notifications.post(ctx, id, Notifications.CH_BILLS, title, text, Notifications.openApp(ctx, AppActivity.ACTION_PAY_CARD, id) { putExtra(AppActivity.EXTRA_ACCOUNT_ID, b.account.id) })
        }
        prefs.setSentCardReminders(due.map { it.key }.toSet())
    }

    /** One reminder per person when something of theirs comes due, and again every few days while it's open (the user's choice). */
    suspend fun remindLoans(p: UserPrefs) {
        val today = LocalDate.now(clock)
        val rows = lending.observeLoans().first()
        val due = rows.mapNotNull { r -> LoanReminders.step(r, today, p.loanDays).takeIf { it > 0 }?.let { r.loan.id to LoanReminders.key(r, it) } }.toMap()
        val sent = prefs.sentLoanReminders()
        val ctx = localized()
        val f = formatter(ctx, p)
        for (n in Notices.loans(rows, today, p.loanDays)) {
            val fresh = n.open.loans.filter { r -> due[r.loan.id]?.let { it !in sent } == true }
            if (fresh.isEmpty() || n.open.net == 0L) continue
            val left = f.format(Money(kotlin.math.abs(n.open.net), CurrencyCode(n.open.currency)))
            val title = ctx.getString(if (n.open.net > 0) R.string.notif_loan_lent else R.string.notif_loan_borrowed, n.open.name, left)
            val text = if (fresh.any { it.loan.dueDate != null }) ctx.getString(R.string.notif_loan_text)
            else ctx.resources.getQuantityString(if (n.open.net > 0) R.plurals.notif_loan_still else R.plurals.notif_loan_still_you, n.days.toInt(), n.days.toInt())
            // One per person: a newer reminder replaces the older one.
            val id = Notifications.loanId(n.open.loans.minOf { it.loan.id })
            Notifications.post(ctx, id, Notifications.CH_LENDING, title, text, Notifications.openApp(ctx, AppActivity.ACTION_OPEN_LENDING, id))
        }
        // Only the keys of what is still open.
        prefs.setSentLoanReminders(due.values.toSet())
    }

    /** Evening nudge for habits at risk today: not logged yet, close to a limit, or a check-in due. */
    suspend fun nudgeHabits() {
        val p = prefs.prefs.first()
        if (!p.onboardingDone) return
        val atRisk = habits.progressNow().filter(com.androidwalesir.accuratemoneytracker.domain.HabitEvaluator::needsNudge)
        if (atRisk.isEmpty()) return
        val ctx = localized()
        Notifications.post(
            ctx, Notifications.HABIT_NUDGE_ID, Notifications.CH_REMINDERS,
            ctx.resources.getQuantityString(R.plurals.notif_habit_title, atRisk.size, atRisk.size),
            atRisk.joinToString(" · ") { it.habit.name },
            Notifications.openApp(ctx, AppActivity.ACTION_OPEN_HABITS, Notifications.HABIT_NUDGE_ID),
        )
    }

    /** The day before a payment the user asked for in Subscriptions, while it can still be cancelled. */
    suspend fun remindBefore(p: UserPrefs) {
        val wanted = prefs.remindBefore()
        if (wanted.isEmpty()) return
        val tomorrow = DayKey.of(LocalDate.now(clock).plusDays(1))
        val due = recurring.observeAll().first().filter { it.id in wanted && it.isActive && it.nextDueLocalDate == tomorrow }
        val sent = prefs.sentBefore()
        val ctx = localized()
        val f = formatter(ctx, p)
        for (rule in due.filter { "${it.id}:$tomorrow" !in sent }) {
            val what = rule.merchant ?: rule.note ?: ctx.getString(kindLabel(rule.kind))
            val id = Notifications.ruleId(rule.id)
            Notifications.post(
                ctx, id, Notifications.CH_BILLS, ctx.getString(R.string.notif_before_title, what), ctx.getString(R.string.notif_before_text, f.format(Money(rule.amountMinor, CurrencyCode(rule.currency)))),
                Notifications.openApp(ctx, AppActivity.ACTION_OPEN_RECURRING, id),
            )
        }
        prefs.setSentBefore(due.map { "${it.id}:$tomorrow" }.toSet())
    }

    private fun postReminders(reminders: List<Reminder>, p: UserPrefs) {
        if (reminders.isEmpty()) return
        val ctx = localized()
        val f = formatter(ctx, p)
        val dateFmt = localizedDate(FormatStyle.MEDIUM, formattingLocale(ctx.resources.configuration.locales[0], p.region))
        for ((rule, date) in reminders) {
            val what = rule.merchant ?: rule.note ?: ctx.getString(kindLabel(rule.kind))
            val amount = f.format(Money(rule.amountMinor, CurrencyCode(rule.currency)))
            Notifications.post(
                ctx, Notifications.ruleId(rule.id), Notifications.CH_BILLS,
                ctx.getString(R.string.notif_reminder_title, what),
                ctx.getString(R.string.notif_reminder_text, amount, dateFmt.format(date)),
                Notifications.openApp(ctx, AppActivity.ACTION_ADD_FROM_RULE, Notifications.ruleId(rule.id)) {
                    putExtra(AppActivity.EXTRA_RULE_ID, rule.id)
                    putExtra(AppActivity.EXTRA_DATE, DayKey.of(date))
                },
            )
        }
    }

    /** Alerts once per threshold per budget period. */
    suspend fun checkBudgets() {
        val p = prefs.prefs.first()
        val base = p.baseCurrency ?: return
        val statuses = budgets.statusesNow()
        if (statuses.isEmpty()) return
        val sent = prefs.sentBudgetAlerts().toMutableSet()
        val ctx = localized()
        val f = formatter(ctx, p)
        var changed = false
        for (s in statuses) {
            val prefix = "${s.budget.id}:${s.range.startKey}:"
            val already = sent.filter { it.startsWith(prefix) }.mapNotNull { it.removePrefix(prefix).toIntOrNull() }.toSet()
            val threshold = BudgetMath.alertFor(s, already) ?: continue
            sent += BudgetMath.alertKey(s, threshold)
            changed = true
            val name = s.budget.categoryId?.let { categories.get(it) }?.let { categoryName(it, ctx.resources) }
                ?: ctx.getString(R.string.budget_overall)
            val text = if (s.remainingMinor >= 0)
                ctx.getString(R.string.notif_budget_left, f.format(Money(s.remainingMinor, base)), f.format(Money(s.limitMinor, base)))
            else ctx.getString(R.string.notif_budget_over, f.format(Money(-s.remainingMinor, base)))
            Notifications.post(
                ctx, Notifications.budgetId(s.budget.id), Notifications.CH_BUDGET,
                ctx.getString(R.string.notif_budget_title, name, s.percent),
                text,
                Notifications.openApp(ctx, AppActivity.ACTION_OPEN_BUDGETS, Notifications.budgetId(s.budget.id)),
            )
        }
        if (changed) {
            // Keep only keys of current periods so the set doesn't grow forever.
            val current = statuses.map { "${it.budget.id}:${it.range.startKey}:" }
            prefs.setSentBudgetAlerts(sent.filter { k -> current.any(k::startsWith) }.toSet())
        }
    }

    /** On the first run of a new week/month, summarises the one that just ended. */
    private suspend fun sendSummaries(p: UserPrefs, base: CurrencyCode) {
        val today = LocalDate.now(clock)
        val sent = prefs.sentSummaries().toMutableSet()
        val firstDay = BudgetRepository.firstDay(p)
        val lastWeek = Periods.weekContaining(today.minusWeeks(1), firstDay)
        val lastMonth = Periods.monthContaining(Periods.monthContaining(today, p.monthStartDay).start.minusDays(1), p.monthStartDay)
        val candidates = listOf(
            "M${lastMonth.startKey}" to lastMonth,
            "W${lastWeek.startKey}" to lastWeek,
        ).filter { it.first !in sent }
        // Only right after a period ends, not for old periods when the setting is switched on later.
        val fresh = candidates.firstOrNull { (_, r) -> !today.isAfter(r.endInclusive.plusDays(3)) } ?: return
        val (key, range) = fresh
        val prev = if (key.startsWith("M")) Periods.monthContaining(range.start.minusDays(1), p.monthStartDay)
        else DateRange(range.start.minusWeeks(1), range.start.minusDays(1))
        val rows = stats.get(StatsFilter(DateRange(prev.start, range.endInclusive)))
        val cur = InsightsCalculator.compute(rows, range, useBase = true)
        val before = InsightsCalculator.perPeriod(rows, listOf(prev), useBase = true).single()
        val ctx = localized()
        val f = formatter(ctx, p)
        val change = InsightsCalculator.changePercent(cur.expenseMinor, before.expenseMinor)
        val title = ctx.getString(if (key.startsWith("M")) R.string.notif_summary_month else R.string.notif_summary_week)
        val text = buildString {
            append(ctx.getString(R.string.notif_summary_text, f.format(Money(cur.expenseMinor, base)), f.format(Money(cur.incomeMinor, base))))
            if (change != null) append(" ").append(ctx.getString(R.string.notif_summary_change, change))
        }
        Notifications.post(
            ctx, Notifications.SUMMARY_ID, Notifications.CH_REPORTS, title, text,
            Notifications.openApp(ctx, AppActivity.ACTION_OPEN_REPORTS, Notifications.SUMMARY_ID),
        )
        sent += key
        prefs.setSentSummaries(sent.sortedDescending().take(8).toSet())
    }

    companion object {
        fun kindLabel(kind: com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringKind) = when (kind) {
            com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringKind.SUBSCRIPTION -> R.string.kind_subscription
            com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringKind.RENT -> R.string.kind_rent
            com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringKind.EMI -> R.string.kind_emi
            com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringKind.SALARY -> R.string.kind_salary
            com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringKind.OTHER -> R.string.kind_other
        }
    }
}
