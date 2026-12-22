package com.androidwalesir.accuratemoneytracker.ui.feature.smartadd

import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitEvaluation
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitPeriod
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitRuleType
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendDirection
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectType
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringKind
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringMode
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringRuleEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.HabitRepository
import com.androidwalesir.accuratemoneytracker.data.repo.LendRepository
import com.androidwalesir.accuratemoneytracker.data.repo.ProjectRepository
import com.androidwalesir.accuratemoneytracker.data.repo.RecurringRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.domain.LoanMath
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands.Make
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.flow.first

/** Something new the user asked for in words, ready to save once they say yes. */
sealed interface NewThing : PendingChange {
    data class Loan(val person: String, val lent: Boolean, val money: Money, val account: AccountEntity?, val due: LocalDate?, val note: String?) : NewThing
    data class PaidBack(val open: LoanMath.Open, val money: Money, val account: AccountEntity) : NewThing
    data class Repeat(val rule: RecurringRuleEntity, val category: CategoryEntity, val account: AccountEntity) : NewThing
    data class Habit(val habit: HabitEntity, val category: CategoryEntity?) : NewThing
    data class Categories(val items: List<CategoryEntity>, val under: CategoryEntity?) : NewThing
    data class Project(val project: ProjectEntity) : NewThing
    data class Account(val account: AccountEntity) : NewThing
    data class Goal(val goal: com.androidwalesir.accuratemoneytracker.data.db.entity.GoalEntity) : NewThing
    /** [money] put aside for [goal] ([out]: taken out); [savedAfter] is where it stands then. */
    data class GoalMoney(val goal: com.androidwalesir.accuratemoneytracker.data.db.entity.GoalEntity, val money: Money, val out: Boolean, val savedAfter: Money) : NewThing
    /** Settled loans with [person] taken off the list, like the swipe in Lending. */
    data class RemoveLoans(val person: String, val ids: List<Long>) : NewThing
    /** Archived, not deleted: its ticks stay, so Undo brings it back as it was. */
    data class RemoveHabit(val habit: HabitEntity) : NewThing
    data class RemoveBudget(val budget: com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetEntity, val category: CategoryEntity?, val money: Money) : NewThing
}

/** Turns what the user wants to set up ([MakeCommands]) into something to confirm, and saves it. Every save returns its undo. */
class MakeRunner @Inject constructor(
    private val lending: LendRepository,
    private val recurring: RecurringRepository,
    private val habits: HabitRepository,
    private val categories: CategoryRepository,
    private val projects: ProjectRepository,
    private val accounts: com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository,
    private val transactions: TransactionRepository,
    private val commands: ChatCommandRunner,
    private val budgets: com.androidwalesir.accuratemoneytracker.data.repo.BudgetRepository,
    private val goals: com.androidwalesir.accuratemoneytracker.data.repo.GoalRepository,
    private val clock: Clock,
) {
    /** What the app knows; [topic] finds the category a word names. */
    data class Known(
        val base: CurrencyCode, val accounts: List<AccountEntity>, val lastAccount: Long?, val categories: List<CategoryEntity>,
        val names: Map<Long, String>, val topic: (String) -> CategoryEntity?,
    )

    /** A question, a confirmation, or why it can't be done. [text] may name the account ("from hdfc"). */
    suspend fun prepare(m: Make, text: String, k: Known): Reply {
        MakeCommands.need(m)?.let { return Reply.Ask(m, it) }
        fun expense(word: String) = k.topic(word.lowercase())?.takeIf { it.type == CategoryType.EXPENSE }
        val own = k.accounts.filter { it.currency == k.base.code }
        val account = own.firstOrNull { a -> a.name.length >= 3 && Regex("(?i)(?<!\\p{L})${Regex.escape(a.name)}(?!\\p{L})").containsMatchIn(text) }
            ?: own.firstOrNull { it.id == k.lastAccount } ?: own.firstOrNull()
        val today = LocalDate.now(clock)
        return when (m) {
            MakeCommands.OneAtATime -> Reply.Note(NoteKind.ONE_LOAN)
            is MakeCommands.Loan -> {
                val money = commands.money(m.amount!!, k.base) ?: return Reply.Note(NoteKind.FAILED)
                val known = lending.observePeople().first().map { it.name }
                val name = known.firstOrNull { it.equals(m.person, true) } ?: known.singleOrNull { it.substringBefore(' ').equals(m.person, true) } ?: m.person!!
                Reply.Confirm(NewThing.Loan(name, m.lent, money, account.takeIf { m.moved }, m.due, m.note))
            }
            is MakeCommands.Settle -> {
                val all = LoanMath.open(lending.observeLoans().first())
                val open = (all.filter { it.name.equals(m.person, true) }.ifEmpty { all.filter { it.name.substringBefore(' ').equals(m.person!!.substringBefore(' '), true) } })
                    .sortedByDescending { it.currency == k.base.code }.firstOrNull() ?: return Reply.Note(NoteKind.NO_LOAN)
                val currency = CurrencyCode(open.currency)
                val money = if (m.amount == null || open.mixed) Money(abs(open.net), currency) else commands.money(m.amount, currency) ?: return Reply.Note(NoteKind.FAILED)
                // With loans both ways only everything at once can be settled.
                if (open.mixed && m.amount != null && commands.money(m.amount, currency) != money) return Reply.Note(NoteKind.TOO_MUCH)
                if (LoanMath.allocate(open, money.minor) == null) return Reply.Note(NoteKind.TOO_MUCH)
                val to = k.accounts.filter { it.currency == open.currency }.let { l -> l.firstOrNull { it.id == account?.id } ?: l.firstOrNull() } ?: return Reply.Note(NoteKind.NO_ACCOUNT)
                Reply.Confirm(NewThing.PaidBack(open, money, to))
            }
            is MakeCommands.Budget -> {
                val money = commands.money(m.amount!!, k.base) ?: return Reply.Note(NoteKind.FAILED)
                val category = m.topic?.let { expense(it) ?: return Reply.Note(NoteKind.NO_CATEGORY) }
                Reply.Confirm(PendingChange.SetBudget(money, category, commands.budget(category, m.weekly)?.let { Money(it.amountMinor, k.base) }, m.weekly))
            }
            is MakeCommands.Repeat -> {
                val money = commands.money(m.amount!!, k.base) ?: return Reply.Note(NoteKind.FAILED)
                if (account == null) return Reply.Note(NoteKind.NO_ACCOUNT)
                val type = if (m.income) CategoryType.INCOME else CategoryType.EXPENSE
                val category = m.name!!.split(' ').firstNotNullOfOrNull { w -> k.topic(w.lowercase())?.takeIf { it.type == type } }
                    ?: k.categories.firstOrNull { it.type == type && it.nameResKey == if (m.income) "other_income" else "other_expense" }
                    ?: return Reply.Note(NoteKind.NO_CATEGORY)
                val rule = RecurringRuleEntity(
                    kind = kindOf(m.name, m.income, category), type = if (m.income) TransactionType.INCOME else TransactionType.EXPENSE, amountMinor = money.minor, currency = k.base.code,
                    accountId = account.id, categoryId = category.id, merchant = m.name, frequency = m.frequency, dayOfPeriod = RecurringRepository.anchorFor(m.frequency, m.first),
                    startDate = DayKey.of(m.first), mode = if (m.remind) RecurringMode.REMIND else RecurringMode.AUTO_CREATE, nextDueLocalDate = DayKey.of(m.first),
                )
                Reply.Confirm(NewThing.Repeat(rule, category, account))
            }
            is MakeCommands.Habit -> {
                val category = m.topic?.let(::expense)
                // "max 300 on momos" must not become a limit on everything.
                if (m.rule == HabitRuleType.MAX_PER_PERIOD && m.topic != null && category == null) return Reply.Note(NoteKind.NO_CATEGORY)
                val rule = if (m.rule == HabitRuleType.NO_SPEND_CATEGORY && category == null) HabitRuleType.MANUAL else m.rule
                val money = m.amount?.takeIf { rule == HabitRuleType.MAX_PER_PERIOD }?.let { commands.money(it, k.base) ?: return Reply.Note(NoteKind.FAILED) }
                Reply.Confirm(
                    NewThing.Habit(
                        HabitEntity(
                            name = m.name!!, ruleType = rule, targetMinor = money?.minor, currency = money?.currency?.code, categoryId = category?.id,
                            period = if (m.weekly) HabitPeriod.WEEK else HabitPeriod.DAY, evaluation = if (rule == HabitRuleType.MANUAL) HabitEvaluation.MANUAL else HabitEvaluation.AUTO, createdAt = 0,
                        ),
                        category,
                    ),
                )
            }
            is MakeCommands.Category -> {
                val type = if (m.income) CategoryType.INCOME else CategoryType.EXPENSE
                val fresh = m.names.filter { n -> k.categories.none { it.type == type && (k.names[it.id] ?: it.name).equals(n, true) } }
                if (fresh.isEmpty()) return Reply.Note(NoteKind.EXISTS)
                val under = m.under?.let { w -> w.lowercase().split(' ').firstNotNullOfOrNull { k.topic(it) }?.takeIf { it.type == type } ?: return Reply.Note(NoteKind.NO_CATEGORY) }
                    // Two levels only: below a subcategory means beside it.
                    ?.let { c -> c.parentId?.let { p -> k.categories.firstOrNull { it.id == p } } ?: c }
                Reply.Confirm(NewThing.Categories(fresh.map { n -> CategoryEntity(parentId = under?.id, name = n, icon = iconFor(n, k), color = under?.color ?: colorFor(n), type = type) }, under))
            }
            is MakeCommands.Account -> {
                if (k.accounts.any { it.name.equals(m.name, true) }) return Reply.Note(NoteKind.EXISTS)
                val money = m.amount?.let { commands.money(it, k.base) ?: return Reply.Note(NoteKind.FAILED) }
                val icon = when (m.type) { AccountType.CASH -> "💵"; AccountType.CREDIT_CARD -> "💳"; AccountType.WALLET -> "👛"; else -> "🏦" }
                // A card's balance is what's owed: a number given for it is left out, the user sets it on the account.
                val opening = if (m.type == AccountType.CREDIT_CARD) 0L else money?.minor ?: 0L
                Reply.Confirm(NewThing.Account(AccountEntity(name = m.name!!, type = m.type, currency = k.base.code, openingBalanceMinor = opening, color = colorFor(m.name), icon = icon, createdAt = 0, updatedAt = 0)))
            }
            is MakeCommands.Goal -> {
                val all = goals.observeGoals().first()
                if (all.any { it.goal.name.equals(m.name, true) }) return Reply.Note(NoteKind.EXISTS)
                val money = commands.money(m.amount!!, k.base) ?: return Reply.Note(NoteKind.FAILED)
                Reply.Confirm(NewThing.Goal(com.androidwalesir.accuratemoneytracker.data.db.entity.GoalEntity(
                    name = m.name!!, icon = goalIcon(m.name), color = colorFor(m.name), targetMinor = money.minor, currency = k.base.code,
                    deadline = m.deadline?.let(DayKey::of), createdAt = 0,
                )))
            }
            is MakeCommands.GoalMoney -> {
                val all = goals.observeGoals().first()
                if (all.isEmpty()) return Reply.Note(NoteKind.NO_GOAL)
                val row = if (m.name == null) all.singleOrNull() ?: return Reply.Ask(m, MakeCommands.Need.NAME)
                else all.firstOrNull { it.goal.name.equals(m.name, true) }
                    ?: all.filter { it.goal.name.contains(m.name, true) || m.name.contains(it.goal.name, true) }.singleOrNull()
                    ?: all.filter { g -> m.name.lowercase().split(' ').any { w -> w.length >= 3 && g.goal.name.lowercase().split(' ').contains(w) } }.singleOrNull()
                    ?: return Reply.Note(NoteKind.NO_GOAL)
                val currency = CurrencyCode(row.goal.currency)
                val money = commands.money(m.amount!!, currency) ?: return Reply.Note(NoteKind.FAILED)
                if (m.out && money.minor > row.savedMinor) return Reply.Note(NoteKind.TOO_MUCH)
                Reply.Confirm(NewThing.GoalMoney(row.goal, money, m.out, Money(row.savedMinor + if (m.out) -money.minor else money.minor, currency)))
            }
            is MakeCommands.Remove -> when (m.thing) {
                MakeCommands.Thing.LOAN -> {
                    val rows = lending.observeLoans().first().filter { !it.loan.isRemoved }
                    val theirs = rows.filter { it.personName.equals(m.name, true) }.ifEmpty { rows.filter { it.personName.substringBefore(' ').equals(m.name!!.substringBefore(' '), true) } }
                    if (theirs.isEmpty()) return Reply.Note(NoteKind.NO_LOAN)
                    // Open loans moved real money: taking them away here would change balances behind the user's back.
                    if (theirs.any { it.settledMinor < it.loan.amountMinor }) return Reply.Note(NoteKind.OPEN_LOAN)
                    Reply.Confirm(NewThing.RemoveLoans(theirs.first().personName, theirs.map { it.loan.id }))
                }
                MakeCommands.Thing.HABIT -> {
                    val all = habits.active()
                    val habit = all.firstOrNull { it.name.equals(m.name, true) } ?: all.filter { it.name.contains(m.name!!, true) || m.name.contains(it.name, true) }.singleOrNull()
                        ?: return Reply.Note(NoteKind.NO_HABIT)
                    Reply.Confirm(NewThing.RemoveHabit(habit))
                }
                MakeCommands.Thing.BUDGET -> {
                    val category = m.name?.let { expense(it) ?: return Reply.Note(NoteKind.NO_CATEGORY) }
                    val budget = commands.budget(category, m.weekly) ?: return Reply.Note(NoteKind.NO_BUDGET)
                    Reply.Confirm(NewThing.RemoveBudget(budget, category, Money(budget.amountMinor, k.base)))
                }
            }
            is MakeCommands.Project -> Reply.Confirm(
                NewThing.Project(
                    ProjectEntity(
                        name = m.name!!, type = if (m.trip) ProjectType.TRIP else ProjectType.OTHER, icon = if (m.trip) "🧳" else "📁", color = colorFor(m.name), startDate = DayKey.of(today),
                        budgetMinor = m.budget?.let { commands.money(it, k.base)?.minor }, budgetCurrency = m.budget?.let { k.base.code }, createdAt = 0, updatedAt = 0,
                    ),
                ),
            )
        }
    }

    /** Saves [c] after the user said yes. Returns how to take it back, or null when it couldn't be done. */
    suspend fun apply(c: NewThing): (suspend () -> Unit)? {
        val today = LocalDate.now(clock)
        return when (c) {
            is NewThing.Loan -> {
                val id = lending.createLoan(c.person, if (c.lent) LendDirection.LENT else LendDirection.BORROWED, c.money, today, c.due, c.note, c.account?.id)
                suspend { lending.deleteLoan(id) }
            }
            is NewThing.PaidBack -> {
                // Read again: something may have been paid since the question.
                val open = LoanMath.open(lending.observeLoans().first()).firstOrNull { it.personId == c.open.personId && it.currency == c.open.currency } ?: return null
                val parts = LoanMath.allocate(open, c.money.minor)?.takeIf { !open.mixed || abs(open.net) == c.money.minor } ?: return null
                lending.settleAll(parts, c.money.currency, c.account.id, today)
            }
            is NewThing.Repeat -> {
                val id = recurring.save(c.rule)
                suspend {
                    // Today's entry may have been made already.
                    transactions.rowsBetween(today.minusDays(1), today.plusDays(1)).filter { it.tx.recurringRuleId == id }.forEach { transactions.delete(it.tx.id) }
                    recurring.get(id)?.let { recurring.delete(it) }
                    Unit
                }
            }
            is NewThing.Habit -> habits.save(c.habit).let { id -> suspend { habits.delete(id); Unit } }
            is NewThing.Categories -> c.items.map { categories.save(it) }.let { ids ->
                // One that is used by now stays; it would take the entries' category away.
                suspend { ids.forEach { categories.delete(it) } }
            }
            is NewThing.Project -> projects.save(c.project).let { id -> suspend { projects.delete(id); Unit } }
            is NewThing.Account -> accounts.save(c.account).let { id -> suspend { accounts.delete(id); Unit } }
            is NewThing.Goal -> goals.save(c.goal).let { id -> suspend { goals.delete(id); Unit } }
            is NewThing.GoalMoney -> goals.deposit(c.goal.id, if (c.out) -c.money.minor else c.money.minor)
            is NewThing.RemoveLoans -> { lending.setRemoved(c.ids, true); suspend { lending.setRemoved(c.ids, false) } }
            is NewThing.RemoveHabit -> {
                val now = habits.get(c.habit.id) ?: return null
                habits.save(now.copy(isArchived = true)); suspend { habits.save(now); Unit }
            }
            is NewThing.RemoveBudget -> {
                val now = commands.budget(c.category, c.budget.period == com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetPeriod.WEEKLY) ?: return null
                budgets.delete(now.id); suspend { budgets.save(now); Unit }
            }
        }
    }

    private fun kindOf(name: String, income: Boolean, category: CategoryEntity): RecurringKind {
        val n = name.lowercase()
        return when {
            income -> if ("salary" in n) RecurringKind.SALARY else RecurringKind.OTHER
            "rent" in n.split(' ') -> RecurringKind.RENT
            Regex("\\b(emi|loan)\\b").containsMatchIn(n) -> RecurringKind.EMI
            "subscription" in n || category.nameResKey == "subscriptions" -> RecurringKind.SUBSCRIPTION
            else -> RecurringKind.OTHER
        }
    }

    private fun iconFor(name: String, k: Known): String {
        val words = name.lowercase().split(Regex("[^\\p{L}]+"))
        return ICONS.firstOrNull { (keys, _) -> words.any { w -> keys.split(' ').any { w == it || w == it + "s" || it.length >= 4 && w.startsWith(it) } } }?.second
            ?: words.filter { it.length >= 3 }.firstNotNullOfOrNull { k.topic(it)?.icon } ?: "🏷️"
    }

    private fun goalIcon(name: String): String {
        val n = name.lowercase()
        return GOAL_ICONS.firstOrNull { (keys, _) -> keys.split(' ').any { Regex("\\b$it").containsMatchIn(n) } }?.second ?: "🎯"
    }

    private fun colorFor(name: String) = COLORS[(name.lowercase().hashCode() and 0x7fffffff) % COLORS.size]

    private companion object {
        val COLORS = com.androidwalesir.accuratemoneytracker.ui.theme.PickerColors
        val GOAL_ICONS = listOf(
            "phone mobile iphone" to "📱", "laptop computer pc macbook" to "💻", "bike scooter activa" to "🏍️", "car" to "🚗", "trip travel holiday vacation flight goa manali" to "✈️",
            "house home flat rent deposit" to "🏠", "wedding shaadi ring" to "💍", "study college course fees education" to "🎓", "gift birthday diwali" to "🎁",
            "rainy emergency fund savings" to "🐷", "health hospital medical doctor" to "🩺",
        )
        val ICONS = listOf(
            "pet dog cat puppy kutta billi" to "🐾", "garden plant flower" to "🪴", "kid child bachche bachcha toy" to "🧸", "baby" to "👶", "gym fitness workout yoga" to "🏋️", "sport cricket football badminton" to "🏏",
            "game gaming" to "🎮", "donation charity daan" to "🤲", "temple puja pooja mandir" to "🛕", "beauty salon parlour haircut makeup" to "💇", "freelance side" to "💻", "invest stock mutual sip share" to "📈",
            "saving" to "🐷", "insurance" to "🛡️", "tax" to "🧾", "maid cleaning laundry" to "🧹", "repair maintenance" to "🔧", "wedding shaadi" to "💍", "festival diwali holi" to "🪔", "office work business" to "💼",
            "parent family mummy papa" to "👪", "friend" to "🧑‍🤝‍🧑", "alcohol beer drink party daaru" to "🍻", "smoke cigarette" to "🚬", "momo snack" to "🥟", "music" to "🎵", "photo camera" to "📷", "book reading" to "📚", "car bike" to "🚗",
        )
    }
}
