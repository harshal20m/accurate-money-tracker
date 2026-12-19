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
import com.androidwalesir.accuratemoneytracker.domain.ChatCommands.Which
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.ChatCommandRunner
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.PendingChange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class ChatCommandRunnerTest {
    @get:Rule val tmp = TemporaryFolder()
    private val now = Instant.parse("2026-12-19T10:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val today = LocalDate.of(2026, 12, 19)
    private val inr = CurrencyCode("INR")
    private lateinit var db: AppDatabase
    private lateinit var scope: CoroutineScope
    private lateinit var tx: TransactionRepository
    private lateinit var budgets: BudgetRepository
    private lateinit var prefs: UserPrefsRepository
    private lateinit var runner: ChatCommandRunner
    private var cash = 0L
    private var food = 0L
    private var coffee = 0L

    @Before fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        prefs = UserPrefsRepository(PreferenceDataStoreFactory.create(scope = scope) { tmp.newFile("p.preferences_pb").also { it.delete() } })
        prefs.completeOnboarding("IN", inr)
        tx = TransactionRepository(db, db.transactionDao(), db.tagDao(), db.merchantRuleDao(), clock)
        budgets = BudgetRepository(db.budgetDao(), StatsRepository(db.statsDao()), prefs, clock)
        runner = ChatCommandRunner(tx, budgets, prefs, clock)
        cash = db.accountDao().insert(AccountEntity(name = "Cash", type = AccountType.CASH, currency = "INR", color = 0, icon = "", createdAt = 0, updatedAt = 0))
        food = db.categoryDao().insert(CategoryEntity(name = "Food", icon = "", color = 0, type = CategoryType.EXPENSE))
        coffee = db.categoryDao().insert(CategoryEntity(name = "Coffee", parentId = food, icon = "", color = 0, type = CategoryType.EXPENSE))
    }

    @After fun tearDown() { db.close(); scope.cancel() }

    private suspend fun add(minor: Long, category: Long, note: String? = null, day: LocalDate = today, source: TransactionSource = TransactionSource.MANUAL) = tx.save(
        TransactionEntity(
            type = TransactionType.EXPENSE, amountMinor = minor, currency = "INR", baseAmountMinor = minor, accountId = cash, categoryId = category, note = note,
            source = source, dateTime = now.toEpochMilli(), zoneId = "UTC", localDate = DayKey.of(day), createdAt = 0, updatedAt = 0,
        ), listOf("trip"),
    )

    private val ids = { w: String -> when (w) { "coffee" -> setOf(coffee); "food" -> setOf(food, coffee); else -> emptySet() } }

    @Test fun findsTheEntryThatIsMeant() = runBlocking {
        val a = add(12_000, coffee)
        val b = add(35_000, food, "Lunch with Raj")
        assertEquals(b, runner.find(Which(), ids)!!.tx.id)
        assertEquals(a, runner.find(Which(listOf("coffee")), ids)!!.tx.id)
        assertEquals("a subcategory counts", b, runner.find(Which(listOf("food")), ids)!!.tx.id)
        assertEquals(b, runner.find(Which(listOf("raj")), ids)!!.tx.id)
        assertEquals(a, runner.find(Which(amount = BigDecimal("120")), ids)!!.tx.id)
        assertNull("no guess when nothing fits", runner.find(Which(listOf("petrol")), ids))
        assertNull(runner.find(Which(income = true), ids))
    }

    @Test fun deletesAndTakesItBack() = runBlocking {
        val a = add(12_000, coffee)
        val undo = runner.apply(PendingChange.DeleteEntry(runner.find(Which(), ids)!!))!!
        assertTrue(tx.get(a)!!.isDeleted)
        undo()
        assertFalse(tx.get(a)!!.isDeleted)
    }

    @Test fun changesOnlyWhatWasAsked() = runBlocking {
        val a = add(12_000, coffee, "Team", source = TransactionSource.SMS)
        val before = tx.get(a)!!
        val undo = runner.apply(PendingChange.ChangeEntry(runner.find(Which(), ids)!!, Money(15_000, inr), null, null))!!
        val after = tx.get(a)!!
        assertEquals(15_000L, after.amountMinor)
        assertEquals(15_000L, after.baseAmountMinor)
        assertEquals(before.copy(amountMinor = 15_000, baseAmountMinor = 15_000, updatedAt = after.updatedAt), after)
        assertEquals(listOf("trip"), tx.tagsFor(a))
        undo()
        assertEquals(12_000L, tx.get(a)!!.amountMinor)
        assertEquals(listOf("trip"), tx.tagsFor(a))
    }

    @Test fun setsOneMonthlyBudgetAndRestoresTheOldOne() = runBlocking {
        runner.apply(PendingChange.SetBudget(Money(2_000_000, inr), null, null))
        val undo = runner.apply(PendingChange.SetBudget(Money(2_500_000, inr), null, null))!!
        assertEquals(2_500_000L, budgets.observeAll().first().single().amountMinor)
        undo()
        assertEquals(2_000_000L, budgets.observeAll().first().single().amountMinor)
    }
}
