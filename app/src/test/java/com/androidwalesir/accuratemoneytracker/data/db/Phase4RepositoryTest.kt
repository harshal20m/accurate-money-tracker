package com.androidwalesir.accuratemoneytracker.data.db

import com.androidwalesir.accuratemoneytracker.data.repo.ClearDataRepository
import com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetPeriod
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitRuleType
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringMode
import com.androidwalesir.accuratemoneytracker.data.repo.BudgetRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.HabitRepository
import com.androidwalesir.accuratemoneytracker.data.repo.RecurringRepository
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.ChatCommandRunner
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.PendingChange
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.NoteKind
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.Reply
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.NewThing
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.MakeRunner
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands
import com.androidwalesir.accuratemoneytracker.domain.LoanMath
import com.androidwalesir.accuratemoneytracker.domain.SplitPerson
import com.androidwalesir.accuratemoneytracker.domain.Split
import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.androidwalesir.accuratemoneytracker.backup.BackupError
import com.androidwalesir.accuratemoneytracker.backup.BackupException
import com.androidwalesir.accuratemoneytracker.backup.BackupManager
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendDirection
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendStatus
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectStatus
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.LendRepository
import com.androidwalesir.accuratemoneytracker.data.repo.ProjectRepository
import com.androidwalesir.accuratemoneytracker.data.repo.StatsFilter
import com.androidwalesir.accuratemoneytracker.data.repo.StatsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.work.WorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class Phase4RepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var scope: CoroutineScope
    private lateinit var store: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>
    private lateinit var prefs: UserPrefsRepository
    private lateinit var txRepo: TransactionRepository
    private lateinit var stats: StatsRepository
    private lateinit var lending: LendRepository
    private lateinit var projects: ProjectRepository
    private val clock = Clock.fixed(Instant.parse("2026-12-18T10:00:00Z"), ZoneOffset.UTC)
    private val inr = CurrencyCode("INR")
    private val month = DateRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
    private var bank = 0L
    private var food = 0L

    @Before fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        store = PreferenceDataStoreFactory.create(scope = scope) { tmp.newFile("p.preferences_pb").also { it.delete() } }
        prefs = UserPrefsRepository(store)
        prefs.completeOnboarding("IN", inr)
        txRepo = TransactionRepository(db, db.transactionDao(), db.tagDao(), db.merchantRuleDao(), clock)
        stats = StatsRepository(db.statsDao())
        lending = LendRepository(db, db.lendDao(), db.transactionDao(), txRepo, prefs, clock)
        projects = ProjectRepository(db.projectDao(), db.transactionDao(), clock)
        bank = db.accountDao().insert(AccountEntity(name = "Bank", type = AccountType.BANK, currency = "INR", color = 0, icon = "", createdAt = 0, updatedAt = 0))
        food = db.categoryDao().insert(CategoryEntity(name = "Food", icon = "", color = 0, type = CategoryType.EXPENSE))
    }

    @After fun tearDown() {
        db.close()
        scope.cancel()
    }

    private fun tx(amount: Long, day: Int, project: Long? = null, type: TransactionType = TransactionType.EXPENSE) =
        TransactionEntity(type = type, amountMinor = amount, currency = "INR", accountId = bank, baseAmountMinor = amount,
            categoryId = if (type == TransactionType.TRANSFER) null else food, projectId = project,
            toAccountId = if (type == TransactionType.TRANSFER) bank else null,
            dateTime = 0, zoneId = "UTC", localDate = day, createdAt = 0, updatedAt = 0)

    private suspend fun balance() = db.accountDao().observeWithBalances().first().single { it.account.id == bank }.balanceMinor

    private val dinner = Money(120_000, inr)
    private fun friends(vararg names: String, paidBy: String? = null) = Split(names.map { SplitPerson(it) }, paidBy)
    private suspend fun owed() = lending.observeLoans().first().associate { it.personName to LoanMath.signed(it) }
    private suspend fun spent() = txRepo.observeDayTotals(20261201, 20261231).first().sumOf { it.expenseMinor }
    private suspend fun matches(minor: Long) =
        db.transactionDao().findSimilar(minor, "INR", false, bank, 0, 0, 0, 20261218, 20261217, 20261219, 20261220, 0)

    @Test fun splitBillCountsOnlyTheOwnShare() = runBlocking {
        val id = lending.saveSplit(tx(40_000, 20261218), emptyList(), dinner, friends("Raj", "Amit"), "Dinner")
        assertEquals("the whole bill left the account", -120_000, balance())
        assertEquals("only the own share is spending", 40_000, spent())
        assertEquals(mapOf("Raj" to 40_000L, "Amit" to 40_000L), owed())
        assertEquals(listOf("Raj", "Amit"), lending.splitWith(id))

        txRepo.delete(id)
        assertEquals(0, balance()); assertEquals(0, spent()); assertTrue(owed().isEmpty())
        txRepo.restore(id)
        assertEquals("Undo brings everything back", -120_000, balance())
        assertEquals(2, owed().size)
    }

    @Test fun aShareThatWasPaidBackStays() = runBlocking {
        val id = lending.saveSplit(tx(40_000, 20261218), emptyList(), dinner, friends("Raj", "Amit"), "Dinner")
        val raj = lending.observeLoans().first().single { it.personName == "Raj" }.loan.id
        lending.settle(raj, Money(40_000, inr), bank, LocalDate.of(2026, 12, 18))
        assertEquals(-80_000, balance())
        txRepo.delete(id)
        assertEquals("Raj's money really moved, both ways", mapOf("Raj" to 0L), owed())
        assertEquals(0, balance())
        txRepo.restore(id)
        assertEquals(-80_000, balance())
    }

    @Test fun settlingAPersonPaysTheOldestFirst() = runBlocking {
        lending.saveSplit(tx(40_000, 20261218), emptyList(), dinner, friends("Raj", "Amit"), "Dinner")
        lending.saveSplit(tx(30_000, 20261210), emptyList(), Money(60_000, inr), friends("Raj"), "Cab")
        suspend fun raj() = LoanMath.open(lending.observeLoans().first()).firstOrNull { it.name == "Raj" }
        assertEquals(70_000, raj()!!.net)
        assertNull("more than is owed", LoanMath.allocate(raj()!!, 70_001))
        val before = balance()
        val undo = lending.settleAll(LoanMath.allocate(raj()!!, 50_000)!!, inr, bank, LocalDate.of(2026, 12, 18))
        assertEquals(before + 50_000, balance())
        assertEquals("the cab is gone, the dinner half paid", listOf("Dinner" to 20_000L), raj()!!.loans.map { it.loan.note to LoanMath.outstanding(it) })
        undo()
        assertEquals(before, balance()); assertEquals(70_000, raj()!!.net)
        lending.settleAll(LoanMath.allocate(raj()!!, 70_000)!!, inr, bank, LocalDate.of(2026, 12, 18))
        assertNull("settled people leave the list", raj())
    }

    @Test fun thingsToldToTheAiAreSavedAndUndone() = runBlocking {
        val day = LocalDate.of(2026, 12, 18)
        val recurring = RecurringRepository(db.recurringDao(), txRepo, clock)
        val habits = HabitRepository(db.habitDao(), stats, db.transactionDao(), prefs, clock)
        val cats = CategoryRepository(db, db.categoryDao())
        val budgetRepo = BudgetRepository(db.budgetDao(), stats, prefs, clock)
        val commands = ChatCommandRunner(txRepo, budgetRepo, prefs, clock)
        val maker = MakeRunner(lending, recurring, habits, cats, projects, com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository(db.accountDao(), clock), txRepo, commands, budgetRepo, com.androidwalesir.accuratemoneytracker.data.repo.GoalRepository(db.goalDao(), clock), clock)
        db.categoryDao().insert(CategoryEntity(name = "other_expense", nameResKey = "other_expense", icon = "📦", color = 0, type = CategoryType.EXPENSE))
        suspend fun ask(text: String): Reply {
            val all = cats.observeAll().first()
            val known = MakeRunner.Known(inr, db.accountDao().observeWithBalances().first().map { it.account }, bank, all, emptyMap()) { w -> all.firstOrNull { it.name.equals(w, true) } }
            return maker.prepare(MakeCommands.read(text, day)!!, text, known)
        }
        suspend fun make(text: String) = maker.apply((ask(text) as Reply.Confirm).change as NewThing)!!
        val before = balance(); val spent = spent()

        val undoLoan = make("lent 500 to raj till friday")
        assertEquals(mapOf("Raj" to 50_000L), owed()); assertEquals(before - 50_000, balance()); assertEquals("no spending", spent, spent())
        assertEquals(NoteKind.TOO_MUCH, (ask("raj paid me back 900") as Reply.Note).kind)
        assertEquals(NoteKind.NO_LOAN, (ask("amit paid me back") as Reply.Note).kind)
        val undoPaid = make("Raj paid me back 200")
        assertEquals(mapOf("Raj" to 30_000L), owed())
        undoPaid(); assertEquals(mapOf("Raj" to 50_000L), owed())
        undoLoan(); assertTrue(owed().isEmpty()); assertEquals(before, balance())

        val undoDebt = make("i owe raj 250")
        assertEquals(mapOf("Raj" to -25_000L), owed()); assertEquals("nothing was paid yet", before, balance())
        undoDebt(); assertTrue(owed().isEmpty())

        val undoRule = make("netflix 199 every month")
        val rule = recurring.observeAll().first().single()
        assertEquals("Netflix", rule.merchant); assertEquals(19_900L, rule.amountMinor); assertEquals(RecurringMode.AUTO_CREATE, rule.mode)
        recurring.processDue(inr)
        assertEquals("today's entry", spent + 19_900, spent())
        undoRule(); assertTrue(recurring.observeAll().first().isEmpty()); assertEquals("gone with its rule", spent, spent())

        val undoHabit = make("add habit max 300 per day on food")
        val habit = habits.observeProgress().first().single().habit
        assertEquals(HabitRuleType.MAX_PER_PERIOD, habit.ruleType); assertEquals(30_000L, habit.targetMinor); assertEquals(food, habit.categoryId)
        undoHabit()
        assertEquals("a limit on something unknown isn't a limit on everything", NoteKind.NO_CATEGORY, (ask("add habit max 300 per day on momos") as Reply.Note).kind)
        assertEquals("nothing to check it with", HabitRuleType.MANUAL, ((ask("habit no smoking") as Reply.Confirm).change as NewThing.Habit).habit.ruleType)

        val undoCategory = make("create category Pets")
        assertEquals("🐾", cats.observeAll().first().single { it.name == "Pets" }.icon)
        assertEquals(NoteKind.EXISTS, (ask("create category pets") as Reply.Note).kind)
        undoCategory(); assertTrue(cats.observeAll().first().none { it.name == "Pets" })

        val budget = ((ask("weekly food budget 2000") as Reply.Confirm).change as PendingChange.SetBudget)
        assertTrue(budget.weekly)
        commands.apply(budget)
        assertEquals(BudgetPeriod.WEEKLY, commands.budget(budget.category, weekly = true)!!.period)
        assertEquals(MakeCommands.Need.AMOUNT, (ask("create a budget") as Reply.Ask).need)

        // A new account, with what's in it.
        val undoAccount = make("add account Kotak with 5000")
        assertEquals(500_000L, db.accountDao().observeWithBalances().first().single { it.account.name == "Kotak" }.balanceMinor)
        assertEquals(NoteKind.EXISTS, (ask("add account kotak") as Reply.Note).kind)
        undoAccount(); assertTrue(db.accountDao().observeWithBalances().first().none { it.account.name == "Kotak" })

        // Taking things away, and Undo brings them back.
        val undoNoBudget = make("delete weekly food budget")
        assertNull(commands.budget(budget.category, weekly = true))
        undoNoBudget(); assertEquals(200_000L, commands.budget(budget.category, weekly = true)!!.amountMinor)
        assertEquals(NoteKind.NO_BUDGET, (ask("delete budget") as Reply.Note).kind)

        make("habit no smoking")
        val undoNoHabit = make("delete habit no smoking")
        assertTrue(habits.active().none { it.name == "No smoking" })
        undoNoHabit(); assertTrue(habits.active().any { it.name == "No smoking" })
        assertEquals(NoteKind.NO_HABIT, (ask("delete habit yoga") as Reply.Note).kind)

        make("lent 500 to raj")
        val afterLoan = balance()
        assertEquals("an open loan moved money: not here", NoteKind.OPEN_LOAN, (ask("delete the loan with raj") as Reply.Note).kind)
        make("raj paid me back")
        fun rajListed() = runBlocking { lending.observeLoans().first().any { !it.loan.isRemoved && it.personName == "Raj" } }
        val undoNoLoan = make("delete the loan with raj")
        assertFalse(rajListed()); assertEquals("what was paid stays paid", afterLoan + 50_000, balance())
        undoNoLoan(); assertTrue(rajListed())

        // Savings goals: start one, put money aside, take some out, all undoable.
        val goals = com.androidwalesir.accuratemoneytracker.data.repo.GoalRepository(db.goalDao(), clock)
        suspend fun phone() = goals.observeGoals().first().singleOrNull { it.goal.name == "New phone" }
        assertEquals(NoteKind.NO_GOAL, (ask("put 500 in my phone goal") as Reply.Note).kind)
        val beforeGoals = balance()
        make("save 30000 for a new phone by june")
        assertEquals("📱", phone()!!.goal.icon); assertEquals(3_000_000L, phone()!!.goal.targetMinor); assertEquals(20270630, phone()!!.goal.deadline)
        assertEquals(NoteKind.EXISTS, (ask("save 30000 for a new phone") as Reply.Note).kind)
        val undoIn = make("put 500 in my phone goal")
        assertEquals(50_000L, phone()!!.savedMinor); assertEquals("accounts never change", beforeGoals, balance())
        make("put 1000 in my goal")
        assertEquals("the only goal needs no name", 150_000L, phone()!!.savedMinor)
        assertEquals(NoteKind.TOO_MUCH, (ask("take 5000 out of phone goal") as Reply.Note).kind)
        make("take 200 out of phone goal"); assertEquals(130_000L, phone()!!.savedMinor)
        undoIn(); assertEquals(80_000L, phone()!!.savedMinor)
        make("new goal bike 80000")
        make("save 50000 for an emergency fund")
        assertEquals("🐷", goals.observeGoals().first().single { it.goal.name == "Emergency fund" }.goal.icon)
        assertEquals("two goals: which one?", MakeCommands.Need.NAME, (ask("put 500 in my goal") as Reply.Ask).need)
    }

    @Test fun anAccountShowsAllItsMonthsAPageAtATime() = runBlocking {
        val cash = db.accountDao().insert(AccountEntity(name = "Cash", type = AccountType.CASH, currency = "INR", color = 0, icon = "", createdAt = 0, updatedAt = 0))
        repeat(700) { txRepo.save(tx(100, 20261101 + it % 28)) }
        txRepo.save(tx(50_000, 20261201, type = TransactionType.INCOME))
        txRepo.save(tx(7_000, 20261202, type = TransactionType.TRANSFER).copy(toAccountId = cash))
        txRepo.delete(txRepo.save(tx(999, 20260101)))

        val months = txRepo.observeAccountMonths(bank).first()
        assertEquals("nothing left out, deleted ones don't count", listOf(202612 to 2, 202611 to 700), months.map { it.month to it.count })
        assertEquals(listOf(50_000L to 7_000L, 0L to 70_000L), months.map { it.inMinor to it.outMinor })
        assertEquals("adds up to the balance", balance(), months.sumOf { it.inMinor - it.outMinor })
        assertEquals("the other side of the transfer", listOf(7_000L to 0L), txRepo.observeAccountMonths(cash).first().map { it.inMinor to it.outMinor })

        val page = txRepo.observeAccountMonth(bank, 202611, 30).first()
        assertEquals(30, page.size); assertEquals("the newest first", 20261128, page.first().tx.localDate)
        assertEquals(700, txRepo.observeAccountMonth(bank, 202611, 1_000).first().size)
    }

    @Test fun clearingOldDaysKeepsBalancesAndOpenLoans() = runBlocking {
        val old = 20250110; val day = LocalDate.of(2025, 1, 10)
        repeat(1_200) { txRepo.save(tx(100, old)) }
        txRepo.save(tx(5_000, 20261201))
        lending.createLoan("Raj", LendDirection.LENT, Money(40_000, inr), day, null, "Open", bank)
        val paid = lending.createLoan("Amit", LendDirection.LENT, Money(30_000, inr), day, null, "Settled", bank)
        lending.settle(paid, Money(30_000, inr), bank, day)
        val before = balance()
        val repo = ClearDataRepository(db, prefs, clock)

        val plan = repo.plan(setOf(old), openLoansToo = false)
        assertEquals(listOf(1_202, 1, 1), listOf(plan.entries, plan.settledGone, plan.openStay))
        assertEquals("looking changes nothing", before, balance())
        repo.clear(setOf(old), openLoansToo = false, keepBalances = true)
        assertEquals("today's balance is still right", before, balance())
        assertEquals("Raj still owes it", mapOf("Raj" to 40_000L), owed())
        assertEquals("really gone, not just hidden", 2, db.clearDao().entries().size)
        assertEquals(listOf(20261201, old), repo.observeDays().first().map { it.day })
        assertTrue("again finds nothing", repo.plan(setOf(old), false).isEmpty)

        repo.clear(setOf(old), openLoansToo = true, keepBalances = false)
        assertTrue(owed().isEmpty())
        assertEquals("without keeping, the balance moves back by the loan", before + 40_000, balance())

        repo.eraseEverything()
        assertTrue(db.accountDao().observeWithBalances().first().isEmpty()); assertEquals(false, prefs.prefs.first().onboardingDone)
    }

    @Test fun settledLoansAreGroupedAndCanBeRemoved() = runBlocking {
        lending.saveSplit(tx(40_000, 20261218), emptyList(), dinner, friends("Raj", "Amit"), "Dinner")
        lending.saveSplit(tx(30_000, 20261210), emptyList(), Money(60_000, inr), friends("Raj"), "Cab")
        suspend fun rows() = lending.observeLoans().first()
        suspend fun groups() = LoanMath.settled(rows()).associate { (name, l) -> name to l.map { it.loan.note } }
        assertTrue(groups().isEmpty())
        lending.settleAll(LoanMath.allocate(LoanMath.open(rows()).first { it.name == "Raj" }, 70_000)!!, inr, bank, LocalDate.of(2026, 12, 18))
        assertEquals("one group per person, the latest first", mapOf("Raj" to listOf("Dinner", "Cab")), groups())

        val before = balance(); val spent = spent()
        val cab = rows().single { it.loan.note == "Cab" }.loan.id
        lending.setRemoved(listOf(cab), true)
        assertEquals(mapOf("Raj" to listOf("Dinner")), groups())
        assertEquals("the money really moved", before, balance()); assertEquals(spent, spent())
        // The repayment was a mistake: the loan is open, so it's on the list again.
        txRepo.delete(lending.observePayments(cab).first().single { it.tx.type == TransactionType.INCOME }.tx.id)
        assertTrue(LoanMath.open(rows()).any { o -> o.loans.any { it.loan.id == cab } })
        lending.setRemoved(listOf(cab), false)
    }

    @Test fun owingEachOtherIsSettledByTheDifference() = runBlocking {
        lending.saveSplit(tx(40_000, 20261218), emptyList(), Money(80_000, inr), friends("Raj"), "Dinner")
        lending.saveSplit(tx(30_000, 20261218), emptyList(), Money(60_000, inr), friends("Raj", paidBy = "Raj"), "Cab")
        val o = LoanMath.open(lending.observeLoans().first()).single()
        assertEquals(10_000, o.net); assertTrue(o.mixed)
        val before = balance()
        lending.settleAll(LoanMath.allocate(o, o.net)!!, inr, bank, LocalDate.of(2026, 12, 18))
        assertEquals("only the difference moves", before + 10_000, balance())
        assertTrue(LoanMath.open(lending.observeLoans().first()).isEmpty())
    }

    @Test fun whenAFriendPaidNothingLeavesTheAccount() = runBlocking {
        lending.saveSplit(tx(40_000, 20261218), emptyList(), dinner, friends("Raj", "Amit", paidBy = "Raj"), "Dinner")
        assertEquals(0, balance())
        assertEquals(40_000, spent())
        assertEquals(mapOf("Raj" to -40_000L), owed())
        assertEquals("the bank never saw it", 0, db.importDao().existing(bank, 20261201, 20261231).size)
    }

    @Test fun theBanksWholeBillIsRecognised() = runBlocking {
        val id = lending.saveSplit(tx(40_000, 20261218), emptyList(), dinner, friends("Raj", "Amit"), "Dinner")
        assertEquals(id, matches(120_000))
        assertNull("the shares are no double entries", txRepo.sameDayTwin(txRepo.get(id)!!))
        val own = matches(40_000)
        assertTrue("a friend's share is no payment of its own", own == null || own == id)
        assertEquals("a statement has it once", listOf(120_000L), db.importDao().existing(bank, 20261201, 20261231).map { it.amountMinor })
    }

    @Test fun loanMovesMoneyButIsNotSpending() = runBlocking {
        val id = lending.createLoan("Ravi", LendDirection.LENT, Money(100_000, inr), LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 15), "rent share", bank)
        assertEquals(-100_000, balance())
        // Not in stats, budgets or calendar totals.
        assertTrue(stats.get(StatsFilter(month)).isEmpty())
        assertTrue(txRepo.observeDayTotals(20261201, 20261231).first().all { it.expenseMinor == 0L })
        assertEquals(1, lending.due(LocalDate.of(2026, 12, 18)).size)

        lending.settle(id, Money(40_000, inr), bank, LocalDate.of(2026, 12, 16))
        assertEquals(LendStatus.PARTIAL, db.lendDao().loan(id)!!.status)
        assertEquals(40_000, lending.loan(id)!!.settledMinor)
        lending.settle(id, Money(60_000, inr), bank, LocalDate.of(2026, 12, 17))
        assertEquals(LendStatus.SETTLED, db.lendDao().loan(id)!!.status)
        assertEquals(0, balance())
        assertTrue(lending.due(LocalDate.of(2026, 12, 18)).isEmpty())

        // Same person is reused; deleting a loan trashes its payments and drops a person with no loans left.
        val second = lending.createLoan("ravi ", LendDirection.BORROWED, Money(5_000, inr), LocalDate.of(2026, 12, 18), null, null, null)
        assertEquals(1, lending.observePeople().first().size)
        lending.deleteLoan(id)
        assertEquals(0, balance()) // the second loan wasn't recorded in an account
        assertEquals(1, lending.observePeople().first().size)
        lending.deleteLoan(second)
        assertTrue(lending.observePeople().first().isEmpty())
    }

    @Test fun correctingTheEntryCorrectsTheLoan() = runBlocking {
        val id = lending.createLoan("Ravi", LendDirection.LENT, Money(100_000, inr), LocalDate.of(2026, 12, 10), null, "rent share", bank)
        lending.settle(id, Money(40_000, inr), bank, LocalDate.of(2026, 12, 16))
        val (opening, back) = lending.observePayments(id).first().map { it.tx }
        assertEquals("Ravi" to true, lending.linkOf(opening)!!.let { it.person to it.opens })
        assertFalse(lending.linkOf(back)!!.opens)
        assertNull(lending.linkOf(tx(5_000, 20261218)))

        // A payment back only changes what is still open.
        val less = back.copy(amountMinor = 10_000, baseAmountMinor = 10_000)
        txRepo.save(less, emptyList()); lending.corrected(back, less)
        assertEquals(mapOf("Ravi" to 90_000L), owed())
        assertEquals(LendStatus.PARTIAL, db.lendDao().loan(id)!!.status)

        // It was 100, a day earlier, not 1,000: the loan says so too, and is paid back.
        val fixed = opening.copy(amountMinor = 10_000, baseAmountMinor = 10_000, localDate = 20261209, note = "rent")
        txRepo.save(fixed, emptyList()); lending.corrected(opening, fixed)
        val loan = db.lendDao().loan(id)!!
        assertEquals(listOf(10_000L, 20261209, "rent", LendStatus.SETTLED), listOf(loan.amountMinor, loan.localDate, loan.note, loan.status))
        assertEquals(0, balance())
    }

    @Test fun projectsGroupWithoutDuplicating() = runBlocking {
        val trip = projects.save(
            ProjectEntity(name = "Goa", type = ProjectType.TRIP, icon = "🧳", color = 0, startDate = 20261210, endDate = 20261220,
                budgetMinor = 50_000, budgetCurrency = "INR", createdAt = 0, updatedAt = 0)
        )
        assertEquals(trip, projects.activeOn(LocalDate.of(2026, 12, 15))?.id)
        assertNull(projects.activeOn(LocalDate.of(2026, 12, 25)))

        val inTrip = txRepo.save(tx(1_000, 20261212))
        txRepo.save(tx(2_000, 20261205)) // before the trip
        txRepo.save(tx(500, 20261213, type = TransactionType.TRANSFER))
        txRepo.save(tx(3_000, 20261214, project = trip))
        val candidates = projects.candidates(trip, DateRange(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 20)))
        assertEquals(listOf(inTrip), candidates.map { it.tx.id })

        projects.assign(listOf(inTrip), trip)
        val summary = projects.observeSummaries().first().single()
        assertEquals(4_000, summary.spentMinor)
        assertEquals(2, summary.txCount)
        assertEquals("Goa", txRepo.observeDay(20261212).first().single().projectName)
        // Still ordinary spending for the month.
        assertEquals(6_000, stats.get(StatsFilter(month)).sumOf { it.amountMinor })
        assertEquals(4_000, stats.get(StatsFilter(DateRange(LocalDate.of(1900, 1, 1), LocalDate.of(2999, 1, 1)), projectId = trip)).sumOf { it.amountMinor })

        val copy = projects.duplicate(trip, "Goa 2027", LocalDate.of(2027, 3, 1))!!
        assertEquals(20270311, projects.get(copy)!!.endDate)
        projects.setStatus(trip, ProjectStatus.COMPLETED)
        assertNull(projects.activeOn(LocalDate.of(2026, 12, 15)))

        projects.delete(trip)
        assertNull(txRepo.get(inTrip)!!.projectId)
        assertNotNull(txRepo.get(inTrip))
    }

    @Test fun backupRestoresEverythingAndRejectsWrongPassword() = runBlocking {
        val backup = BackupManager(context, db, store, prefs, WorkScheduler(context), clock)
        txRepo.save(tx(1_234, 20261201), listOf("work", "lunch"))
        lending.createLoan("Asha", LendDirection.LENT, Money(9_900, inr), LocalDate.of(2026, 12, 2), null, null, bank)
        prefs.setMonthStartDay(25)
        prefs.setAppLock(true)
        prefs.setCloudBackup(true, "someone@example.com")
        val file = tmp.newFile("b.amtbackup")
        val uri = Uri.fromFile(file)
        backup.create(uri, "secret-pass".toCharArray())
        assertTrue(file.length() > 0)
        assertTrue(prefs.prefs.first().lastBackupAt > 0)

        // Change things after the backup.
        txRepo.save(tx(777, 20261203))
        db.accountDao().insert(AccountEntity(name = "New", type = AccountType.CASH, currency = "INR", color = 0, icon = "", createdAt = 0, updatedAt = 0))
        prefs.setMonthStartDay(1)
        prefs.setAppLock(false)
        prefs.setCloudBackup(false, null)

        try {
            backup.restore(uri, "wrong-pass".toCharArray()); fail()
        } catch (e: BackupException) {
            assertEquals(BackupError.WRONG_PASSWORD, e.error)
        }
        assertEquals(2, db.accountDao().count()) // untouched

        val info = backup.inspect(uri, "secret-pass".toCharArray())
        assertEquals(2, info.transactions)
        backup.restore(uri, "secret-pass".toCharArray())
        assertEquals(1, db.accountDao().count())
        assertEquals(listOf(1_234L), txRepo.observeDay(20261201).first().map { it.tx.amountMinor })
        assertTrue(txRepo.observeDay(20261203).first().isEmpty())
        assertEquals(listOf("lunch", "work"), txRepo.tagsFor(txRepo.observeDay(20261201).first().single().tx.id))
        assertEquals("Asha", lending.observeLoans().first().single().personName)
        assertEquals(-1_234 - 9_900L, balance())
        val p = prefs.prefs.first()
        assertEquals(25, p.monthStartDay)
        assertEquals(inr, p.baseCurrency)
        // Device security choices are not part of a backup.
        assertEquals(false, p.appLock)
        // Nor is the Drive backup setting (it belongs to this device's account and keystore).
        assertEquals(false, p.cloud.enabled)
        assertNull(p.cloud.account)
    }

}
