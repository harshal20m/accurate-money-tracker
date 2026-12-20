package com.androidwalesir.accuratemoneytracker.ui

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.AppDatabase
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionSource
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.BudgetRepository
import com.androidwalesir.accuratemoneytracker.data.repo.StatsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetPeriod
import com.androidwalesir.accuratemoneytracker.data.db.entity.Frequency
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendDirection
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringKind
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringMode
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringRuleEntity
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.LendRepository
import com.androidwalesir.accuratemoneytracker.data.repo.RecurringRepository
import com.androidwalesir.accuratemoneytracker.domain.MoneyQuestions
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.Fact
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.MoneyFacts
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.forAi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
class MoneyFactsTest {
    @get:Rule val tmp = TemporaryFolder()
    private val now = Instant.parse("2026-12-19T10:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val inr = CurrencyCode("INR")
    private lateinit var db: AppDatabase
    private lateinit var scope: CoroutineScope
    private lateinit var budgets: BudgetRepository
    private lateinit var recurring: RecurringRepository
    private lateinit var lending: LendRepository
    private lateinit var facts: MoneyFacts
    private lateinit var cats: MoneyFacts.Categories
    private var cash = 0L
    private var food = 0L
    private var shopping = 0L

    @Before fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val prefs = UserPrefsRepository(PreferenceDataStoreFactory.create(scope = scope) { tmp.newFile("p.preferences_pb").also { it.delete() } })
        prefs.completeOnboarding("IN", inr)
        val tx = TransactionRepository(db, db.transactionDao(), db.tagDao(), db.merchantRuleDao(), clock)
        budgets = BudgetRepository(db.budgetDao(), StatsRepository(db.statsDao()), prefs, clock)
        recurring = RecurringRepository(db.recurringDao(), tx, clock)
        lending = LendRepository(db, db.lendDao(), db.transactionDao(), tx, prefs, clock)
        facts = MoneyFacts(tx, AccountRepository(db.accountDao(), clock), budgets, recurring, lending, prefs, clock)
        cash = db.accountDao().insert(AccountEntity(name = "Cash", type = AccountType.CASH, currency = "INR", color = 0, icon = "", openingBalanceMinor = 5_000_00, createdAt = 0, updatedAt = 0))
        food = db.categoryDao().insert(CategoryEntity(name = "Food", icon = "F", color = 0, type = CategoryType.EXPENSE))
        val coffee = db.categoryDao().insert(CategoryEntity(name = "Coffee", parentId = food, icon = "", color = 0, type = CategoryType.EXPENSE))
        shopping = db.categoryDao().insert(CategoryEntity(name = "Shopping", icon = "S", nameResKey = "shopping", color = 0, type = CategoryType.EXPENSE))
        val all = listOf(food to "Food", coffee to "Coffee", shopping to "Shopping").map { (id, _) -> db.categoryDao().get(id)!! }
        cats = MoneyFacts.Categories(all, emptyMap()) { w -> all.firstOrNull { it.name.equals(w, ignoreCase = true) } }
        // November: 1,000 up to the 19th, 9,000 after it.
        spend(700, food, 11, 5, "Swiggy"); spend(300, shopping, 11, 10, "Myntra"); spend(9000, shopping, 11, 25, "Croma")
        // December so far: 2,500.
        spend(400, food, 12, 3, "Swiggy"); spend(100, coffee, 12, 18, "Starbucks"); spend(2000, shopping, 12, 12, "Amazon")
        spend(50000, null, 12, 1, "Salary", TransactionType.INCOME)
        Unit
    }

    @After fun tearDown() { db.close(); scope.cancel() }

    private suspend fun spend(amount: Long, category: Long?, month: Int, day: Int, merchant: String, type: TransactionType = TransactionType.EXPENSE) {
        db.transactionDao().insert(TransactionEntity(
            type = type, amountMinor = amount * 100, currency = "INR", accountId = cash, baseAmountMinor = amount * 100, categoryId = category, merchant = merchant,
            dateTime = 0, zoneId = "UTC", localDate = DayKey.of(LocalDate.of(2026, month, day)), source = TransactionSource.MANUAL, createdAt = 0, updatedAt = 0,
        ))
    }

    private fun ask(text: String) = runBlocking { facts.answer(MoneyQuestions.read(text) { cats.find(it) != null }!!, cats) }
    private fun rs(n: Long) = Money(n * 100, inr)
    private inline fun <reified T : Fact> List<Fact>.one() = filterIsInstance<T>().single()

    @Test fun comparesTheSameDays() {
        val f = ask("did I spend more than last month?")
        val c = f.one<Fact.Compare>()
        assertEquals(rs(2500), c.now); assertEquals("not the 9,000 on the 25th", rs(1000), c.before)
        assertEquals("Shopping", f.one<Fact.Grew>().about.name); assertEquals(rs(1700), f.one<Fact.Grew>().by)
    }

    @Test fun categoriesIncludeTheirSubcategoriesAndShopsAreFound() {
        val c = ask("am I spending less on food than last month?").one<Fact.Compare>()
        assertEquals(rs(500), c.now); assertEquals(rs(700), c.before); assertEquals("Food", c.about!!.name)
        assertEquals(rs(400), ask("did I spend more on swiggy than last month?").one<Fact.Compare>().now)
        assertEquals("biscuits", ask("did I spend more on biscuits than last month?").one<Fact.Never>().about.name)
    }

    @Test fun biggestMostAndLastTime() {
        assertEquals(listOf("Amazon"), ask("what was my biggest expense this month?").one<Fact.Biggest>().rows.map { it.tx.merchant })
        assertEquals(listOf("Amazon", "Swiggy", "Starbucks"), ask("what were my biggest expenses this month?").one<Fact.Biggest>().rows.map { it.tx.merchant })
        assertEquals("Croma", ask("biggest expense in november?").one<Fact.Biggest>().rows.first().tx.merchant)
        assertEquals("Amazon", ask("which shop gets most of my cash?").one<Fact.Top>().items.first().first.name)
        assertEquals("Croma", ask("biggest expense last month?").one<Fact.Biggest>().rows.first().tx.merchant)
        assertEquals(listOf("Shopping" to rs(2000), "Food" to rs(500)), ask("where did my money go?").one<Fact.Top>().items.map { it.first.name to it.second })
        assertEquals("Starbucks", ask("when did I last spend on food?").one<Fact.LastTime>().row.tx.merchant)
        assertEquals(rs(10000), ask("how much do I usually spend?").one<Fact.Average>().perMonth)
    }

    @Test fun affordLooksAtTheBudgetFirst() = runBlocking {
        val without = ask("can I afford shoes for 3000?").one<Fact.Afford>()
        assertEquals(false, without.budget); assertEquals(rs(5000 + 50000 - 10000 - 2500 - 3000), without.left)
        budgets.save(BudgetEntity(amountMinor = 5000_00, period = BudgetPeriod.MONTHLY))
        val with = ask("can I afford shoes for 3000?").one<Fact.Afford>()
        assertEquals(true, with.budget); assertEquals(rs(-500), with.left)
        val left = ask("how much budget is left?").one<Fact.BudgetLeft>()
        assertEquals(rs(2500), left.left); assertEquals(13, left.days)
    }

    @Test fun adviceEndsWithATipForWhatGrew() {
        val f = ask("how can I spend less?")
        assertTrue(f.first() is Fact.Compare)
        assertEquals("shopping", (f.last() as Fact.Tip).key)
    }

    @Test fun billsAndLoans() = runBlocking {
        assertTrue(ask("what bills are due?").single() is Fact.Nothing)
        assertTrue(ask("who owes me money?").single() is Fact.Nothing)
        recurring.save(RecurringRuleEntity(
            kind = RecurringKind.entries.first(), type = TransactionType.EXPENSE, amountMinor = 649_00, currency = "INR", accountId = cash, categoryId = shopping, merchant = "Netflix",
            frequency = Frequency.MONTHLY, startDate = 20261222, mode = RecurringMode.entries.first(), nextDueLocalDate = 20261222,
        ))
        assertEquals(Triple("Netflix", rs(649), LocalDate.of(2026, 12, 22)), ask("what bills are due?").one<Fact.Bills>().items.single())
        lending.createLoan("Raj", LendDirection.LENT, rs(2000), LocalDate.of(2026, 12, 10), null, null, cash)
        assertEquals("Raj" to rs(2000), ask("who owes me money?").one<Fact.Loans>().items.single())
        // What may go to an online model never names people.
        val online = facts.overview(cats).joinToString { it.forAi() }
        assertTrue(online, "Raj" !in online && "Netflix" in online)
        assertEquals("and the loan isn't spending", rs(2500), ask("did I spend more than last month?").one<Fact.Compare>().now)
    }
}
