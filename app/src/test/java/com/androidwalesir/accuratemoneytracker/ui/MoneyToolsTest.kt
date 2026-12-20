package com.androidwalesir.accuratemoneytracker.ui

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.androidwalesir.accuratemoneytracker.ai.Tool
import com.androidwalesir.accuratemoneytracker.ai.ToolRequest
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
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
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.LendRepository
import com.androidwalesir.accuratemoneytracker.data.repo.RecurringRepository
import com.androidwalesir.accuratemoneytracker.domain.SmallTalk.Period
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.ChatCommandRunner
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.MoneyFacts
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.MoneyTools
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.PendingChange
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

/** The user's own data and messages from the screenshots of 20 December. */
@RunWith(RobolectricTestRunner::class)
class MoneyToolsTest {
    @get:Rule val tmp = TemporaryFolder()
    private val clock = Clock.fixed(Instant.parse("2026-12-20T10:00:00Z"), ZoneOffset.UTC)
    private val inr = CurrencyCode("INR")
    private lateinit var db: AppDatabase
    private lateinit var scope: CoroutineScope
    private lateinit var tx: TransactionRepository
    private lateinit var tools: MoneyTools
    private lateinit var runner: ChatCommandRunner
    private lateinit var cats: MoneyFacts.Categories
    private var cash = 0L

    @Before fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val prefs = UserPrefsRepository(PreferenceDataStoreFactory.create(scope = scope) { tmp.newFile("p.preferences_pb").also { it.delete() } })
        prefs.completeOnboarding("IN", inr)
        tx = TransactionRepository(db, db.transactionDao(), db.tagDao(), db.merchantRuleDao(), clock)
        val budgets = BudgetRepository(db.budgetDao(), StatsRepository(db.statsDao()), prefs, clock)
        tools = MoneyTools(tx, MoneyFacts(tx, AccountRepository(db.accountDao(), clock), budgets, RecurringRepository(db.recurringDao(), tx, clock), LendRepository(db, db.lendDao(), db.transactionDao(), tx, prefs, clock), prefs, clock), clock)
        runner = ChatCommandRunner(tx, budgets, prefs, clock)
        cash = db.accountDao().insert(AccountEntity(name = "Cash", type = AccountType.CASH, currency = "INR", color = 0, icon = "", createdAt = 0, updatedAt = 0))
        suspend fun cat(key: String, name: String, parent: Long? = null) = db.categoryDao().insert(CategoryEntity(name = name, nameResKey = key, parentId = parent, icon = key, color = 0, type = CategoryType.EXPENSE))
        val food = cat("food", "Food & drink"); val rest = cat("restaurants", "Restaurants", food); val coffee = cat("coffee", "Coffee", food)
        val transport = cat("transport", "Transport"); val rail = cat("public_transport", "Public transport", transport); val taxi = cat("taxi", "Taxi", transport)
        val travel = cat("travel", "Travel"); val bills = cat("bills", "Bills")
        val all = listOf(food, rest, coffee, transport, rail, taxi, travel, bills).map { db.categoryDao().get(it)!! }
        cats = MoneyFacts.Categories(all, emptyMap()) { null }
        spend(1400, rest, 19, "hotel", 1); spend(200, coffee, 18, "chai", 2); spend(600, rail, 19, "train", 3); spend(500, taxi, 17, "uber", 4); spend(1200, bills, 16, "recharge", 5)
        Unit
    }

    @After fun tearDown() { db.close(); scope.cancel() }

    private suspend fun spend(amount: Long, category: Long, day: Int, note: String, added: Long) {
        db.transactionDao().insert(TransactionEntity(
            type = TransactionType.EXPENSE, amountMinor = amount * 100, currency = "INR", accountId = cash, baseAmountMinor = amount * 100, categoryId = category, note = note,
            dateTime = 0, zoneId = "UTC", localDate = DayKey.of(LocalDate.of(2026, 12, day)), source = TransactionSource.MANUAL, createdAt = added, updatedAt = added,
        ))
    }

    private fun find(r: ToolRequest) = runBlocking { tools.find(r, cats) }
    private fun rows(r: ToolRequest) = find(r) as MoneyTools.Found.Rows
    private fun total(about: String) = rows(ToolRequest(Tool.TOTAL, about)).rows.sumOf { it.tx.amountMinor } / 100

    @Test fun wordsFindTheirCategory() {
        assertEquals(1100, total("transport")); assertEquals("all of Transport, not one entry", 1100, total("vehicle"))
        assertEquals("a typo", 1100, total("trasnport")); assertEquals("with Restaurants and Coffee", 1600, total("food"))
        assertEquals("only what is called hotel", 1400, total("hotel")); assertEquals(500, total("uber"))
        assertEquals("the model left the word out", 1100, rows(ToolRequest(Tool.TOTAL, maybe = "transport")).rows.sumOf { it.tx.amountMinor } / 100)
    }

    @Test fun whatIsUnknownIsSaidNotGuessed() {
        val f = find(ToolRequest(Tool.TOTAL, "spaceship")) as MoneyTools.Found.Unknown
        assertEquals("spaceship", f.word); assertTrue("things to tap", f.ideas.isNotEmpty())
        assertTrue(find(ToolRequest(Tool.DELETE, maybe = "xyz")) is MoneyTools.Found.Unknown)
        assertEquals("a word that names nothing is ignored when only looking", 5, rows(ToolRequest(Tool.SHOW, maybe = "quickly")).rows.size)
    }

    @Test fun travellingLeadsToTransport() {
        val f = rows(ToolRequest(Tool.TOTAL, "travelling"))
        assertEquals("Travel", f.subject!!.about.name); assertTrue(f.rows.isEmpty())
        assertTrue(f.ideas.map { it.name }.toString(), "Transport" in f.ideas.map { it.name })
    }

    @Test fun sortingAndPeriods() {
        assertEquals("hotel", rows(ToolRequest(Tool.SHOW, sort = ToolRequest.Sort.BIGGEST)).rows.first().tx.note)
        assertEquals("chai", rows(ToolRequest(Tool.SHOW, sort = ToolRequest.Sort.SMALLEST)).rows.first().tx.note)
        assertEquals(setOf("hotel", "train"), rows(ToolRequest(Tool.SHOW, period = Period.Yesterday)).rows.map { it.tx.note }.toSet())
        assertEquals("the one added last, whatever its day", "recharge", rows(ToolRequest(Tool.DELETE)).rows.first().tx.note)
        assertEquals("hotel", rows(ToolRequest(Tool.CHANGE, oldAmount = java.math.BigDecimal(1400), amount = java.math.BigDecimal(1200))).rows.single().tx.note)
    }

    @Test fun severalEntriesAreDeletedTogetherAndComeBack() = runBlocking {
        val two = rows(ToolRequest(Tool.DELETE, "food")).rows
        assertEquals(2, two.size); assertEquals("finding alone deletes nothing", 5, rows(ToolRequest(Tool.SHOW)).rows.size)
        val undo = runner.apply(PendingChange.DeleteEntries(two))!!
        assertEquals(3, rows(ToolRequest(Tool.SHOW)).rows.size)
        undo()
        assertEquals(5, rows(ToolRequest(Tool.SHOW)).rows.size)
        assertEquals(listOf("chai"), tools.rows(listOf(two.first { it.tx.note == "chai" }.tx.id, 999L)).map { it.tx.note })
    }
}
