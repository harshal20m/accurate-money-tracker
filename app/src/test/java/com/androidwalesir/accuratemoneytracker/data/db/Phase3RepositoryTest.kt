package com.androidwalesir.accuratemoneytracker.data.db

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.Frequency
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringKind
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringMode
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringRuleEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionSource
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.RecurringRepository
import com.androidwalesir.accuratemoneytracker.data.repo.StatsFilter
import com.androidwalesir.accuratemoneytracker.data.repo.StatsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionFilter
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class Phase3RepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var txRepo: TransactionRepository
    private lateinit var stats: StatsRepository
    private val clock = Clock.fixed(Instant.parse("2026-12-18T10:00:00Z"), ZoneOffset.UTC)
    private var bank = 0L
    private var usd = 0L
    private var food = 0L
    private var coffee = 0L
    private var rent = 0L

    @Before fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        txRepo = TransactionRepository(db, db.transactionDao(), db.tagDao(), db.merchantRuleDao(), clock)
        stats = StatsRepository(db.statsDao())
        fun acc(n: String, c: String) = AccountEntity(name = n, type = AccountType.BANK, currency = c, color = 0, icon = "", createdAt = 0, updatedAt = 0)
        bank = db.accountDao().insert(acc("Bank", "INR"))
        usd = db.accountDao().insert(acc("Dollars", "USD"))
        food = db.categoryDao().insert(CategoryEntity(name = "Food", icon = "", color = 0, type = CategoryType.EXPENSE))
        coffee = db.categoryDao().insert(CategoryEntity(name = "Coffee", parentId = food, icon = "", color = 0, type = CategoryType.EXPENSE))
        rent = db.categoryDao().insert(CategoryEntity(name = "Rent", icon = "", color = 0, type = CategoryType.EXPENSE))
    }

    @After fun tearDown() = db.close()

    private fun tx(amount: Long, day: Int, cat: Long?, acct: Long = bank, currency: String = "INR", base: Long? = amount,
                   type: TransactionType = TransactionType.EXPENSE, project: Long? = null, merchant: String? = null) =
        TransactionEntity(type = type, amountMinor = amount, currency = currency, accountId = acct, baseAmountMinor = base,
            categoryId = cat, projectId = project, merchant = merchant, toAccountId = if (type == TransactionType.TRANSFER) usd else null,
            dateTime = 0, zoneId = "UTC", localDate = day, createdAt = 0, updatedAt = 0)

    @Test fun categoriesUsedMostComeFirst() = runTest {
        repeat(3) { txRepo.save(tx(100, 20261205 + it, coffee)) }
        repeat(2) { txRepo.save(tx(9_000, 20261205 + it, rent)) }
        txRepo.save(tx(1, 20261220, food))
        // Deleted, older, and other kinds of entries don't count.
        repeat(4) { txRepo.delete(txRepo.save(tx(1, 20261206, food))) }
        repeat(5) { txRepo.save(tx(1, 20260801, food)) }
        repeat(5) { txRepo.save(tx(1, 20261207, food, type = TransactionType.INCOME)) }
        repeat(5) { txRepo.save(tx(700, 20261209, null, type = TransactionType.TRANSFER)) }
        suspend fun used(limit: Int) = db.transactionDao().mostUsedCategoryIds(TransactionType.EXPENSE, 20260926, limit)
        assertEquals(listOf(coffee, rent, food), used(6))
        assertEquals(listOf(coffee, rent), used(2))
    }

    @Test fun statsQueryFiltersAndExcludesProjectsAndTransfers() = runTest {
        // No ProjectDao until Phase 4: insert the project directly.
        db.openHelper.writableDatabase.execSQL(
            "INSERT INTO projects (id, name, type, icon, color, startDate, excludeFromMonthlyStats, status, createdAt, updatedAt) " +
                "VALUES (1, 'Wedding', 'EVENT', '', 0, 20261201, 1, 'ACTIVE', 0, 0)"
        )
        val wedding = 1L
        txRepo.save(tx(100, 20261205, coffee))
        txRepo.save(tx(200, 20261206, food))
        txRepo.save(tx(300, 20261207, rent))
        txRepo.save(tx(50_000, 20261208, food, project = wedding))
        txRepo.save(tx(700, 20261209, null, type = TransactionType.TRANSFER))
        txRepo.save(tx(1500, 20261210, food, acct = usd, currency = "USD", base = null))
        txRepo.delete(txRepo.save(tx(9, 20261211, food)))
        txRepo.save(tx(1, 20261101, food)) // outside

        val dec = DateRange(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31"))
        val all = stats.observe(StatsFilter(dec)).first()
        assertEquals(4, all.size)
        assertEquals(food, all.single { it.categoryId == coffee }.topCategoryId)

        assertEquals(5, stats.get(StatsFilter(dec, includeExcludedProjects = true)).size)
        assertEquals(setOf(100L, 200L, 1500L), stats.get(StatsFilter(dec, categoryIds = setOf(food))).map { it.amountMinor }.toSet())
        assertEquals(listOf(1500L), stats.get(StatsFilter(dec, currency = "USD")).map { it.amountMinor })
        assertEquals(listOf(1500L), stats.get(StatsFilter(dec, accountIds = setOf(usd))).map { it.amountMinor })
        assertEquals(listOf("INR", "USD"), stats.observeCurrencies().first())
    }

    @Test fun recurringLinksTheBankEntryAndRunsOnceWhenJobsOverlap() = kotlinx.coroutines.runBlocking {
        val repo = RecurringRepository(db.recurringDao(), txRepo, clock)
        val today = LocalDate.now(clock)
        suspend fun rule(amount: Long) = db.recurringDao().insert(
            RecurringRuleEntity(
                kind = RecurringKind.RENT, type = TransactionType.EXPENSE, amountMinor = amount, currency = "INR", accountId = bank,
                categoryId = rent, frequency = Frequency.MONTHLY, dayOfPeriod = today.dayOfMonth, startDate = DayKey.of(today),
                mode = RecurringMode.AUTO_CREATE, nextDueLocalDate = DayKey.of(today),
            )
        )
        // The bank message for the rent was already added yesterday.
        val paid = txRepo.save(tx(25_000_00, DayKey.of(today.minusDays(1)), rent).copy(source = TransactionSource.SMS))
        val rentRule = rule(25_000_00)
        rule(999_00)
        // The daily job and the one at app start, together.
        List(4) { async(Dispatchers.IO) { repo.processDue(CurrencyCode("INR"), ZoneOffset.UTC) } }.awaitAll()
        val all = txRepo.search(TransactionFilter()).first()
        assertEquals(setOf(25_000_00L, 999_00L), all.map { it.tx.amountMinor }.toSet())
        assertEquals(2, all.size)
        assertEquals(rentRule, txRepo.get(paid)!!.recurringRuleId)
    }

    @Test fun recurringCatchesUpOnceAndRemindsSeparately() = runTest {
        val repo = RecurringRepository(db.recurringDao(), txRepo, clock)
        val start = LocalDate.parse("2026-10-31")
        val id = db.recurringDao().insert(
            RecurringRuleEntity(
                kind = RecurringKind.RENT, type = TransactionType.EXPENSE, amountMinor = 25_000_00, currency = "INR", accountId = bank,
                categoryId = rent, frequency = Frequency.MONTHLY, dayOfPeriod = 31, startDate = DayKey.of(start),
                mode = RecurringMode.AUTO_CREATE, nextDueLocalDate = DayKey.of(start),
            )
        )
        val remind = db.recurringDao().insert(
            RecurringRuleEntity(
                kind = RecurringKind.SUBSCRIPTION, type = TransactionType.EXPENSE, amountMinor = 10_00, currency = "USD", accountId = usd,
                categoryId = food, frequency = Frequency.WEEKLY, startDate = 20261201, mode = RecurringMode.REMIND, nextDueLocalDate = 20261201,
            )
        )
        val reminders = repo.processDue(CurrencyCode("INR"), ZoneOffset.UTC)
        assertEquals(listOf(remind), reminders.map { it.rule.id })
        assertEquals(LocalDate.parse("2026-12-15"), reminders.single().date)

        val created = txRepo.search(TransactionFilter()).first()
        assertEquals(listOf(20261130, 20261031), created.map { it.tx.localDate })
        assertEquals(TransactionSource.RECURRING, created.first().tx.source)
        assertEquals(id, created.first().tx.recurringRuleId)
        assertEquals(25_000_00L, created.first().tx.baseAmountMinor)
        assertEquals(20261231, db.recurringDao().get(id)!!.nextDueLocalDate)
        assertEquals(20261222, db.recurringDao().get(remind)!!.nextDueLocalDate)

        // A second run the same day creates nothing new.
        assertEquals(emptyList<Any>(), repo.processDue(CurrencyCode("INR"), ZoneOffset.UTC))
        assertEquals(2, txRepo.search(TransactionFilter()).first().size)

        // Re-saving a rule whose start is in the past schedules from today without back-filling.
        val again = repo.save(db.recurringDao().get(id)!!.copy(startDate = 20260131))
        assertEquals(20261231, db.recurringDao().get(again)!!.nextDueLocalDate)
    }

    @Test fun aPaymentNeverStopsSilently() = runTest {
        val repo = RecurringRepository(db.recurringDao(), txRepo, clock)
        val today = LocalDate.now(clock)
        val id = db.recurringDao().insert(
            RecurringRuleEntity(
                kind = RecurringKind.RENT, type = TransactionType.EXPENSE, amountMinor = 25_000_00, currency = "INR", accountId = usd,
                categoryId = coffee, frequency = Frequency.WEEKLY, startDate = DayKey.of(today.minusDays(8)),
                mode = RecurringMode.AUTO_CREATE, nextDueLocalDate = DayKey.of(today.minusDays(8)),
            )
        )
        // Its category, the one above and its account can't be deleted, though they have no entries.
        val categories = CategoryRepository(db, db.categoryDao())
        val accounts = AccountRepository(db.accountDao(), clock)
        assertEquals(listOf(false, false, true), listOf(coffee, food, rent).map { categories.canDelete(it) })
        assertEquals(listOf(true, false), listOf(bank, usd).map { accounts.canDelete(it) })

        // One that lost its category in an earlier version asks for the entry, once for the time that passed.
        db.recurringDao().update(db.recurringDao().get(id)!!.copy(categoryId = null))
        val reminders = repo.processDue(CurrencyCode("INR"), ZoneOffset.UTC)
        assertEquals(listOf(today.minusDays(1)), reminders.map { it.date })
        assertEquals(emptyList<Any>(), txRepo.search(TransactionFilter()).first())
        assertEquals(DayKey.of(today.plusDays(6)), db.recurringDao().get(id)!!.nextDueLocalDate)
    }

    @Test fun knownBrandsBringTheirCategory() = runTest {
        assertNull("no such category here", txRepo.suggestCategory("Swiggy"))
        val delivery = db.categoryDao().insert(CategoryEntity(name = "food_delivery", nameResKey = "food_delivery", parentId = food, icon = "", color = 0, type = CategoryType.EXPENSE))
        assertEquals(delivery, txRepo.suggestCategory("Swiggy"))
        txRepo.save(tx(100, 20261205, coffee, merchant = "Swiggy"))
        assertEquals("what the user chose comes first", coffee, txRepo.suggestCategory("swiggy"))
        assertEquals(delivery, txRepo.suggestCategory("Zomato"))
        db.categoryDao().update(db.categoryDao().get(delivery)!!.copy(isArchived = true))
        assertNull(txRepo.suggestCategory("Zomato"))
    }

    @Test fun learnsMerchantCategoriesFromEdits() = runTest {
        assertNull(txRepo.suggestCategory("Blue Tokai"))
        val id = txRepo.save(tx(100, 20261205, food, merchant = "Blue Tokai"))
        assertEquals(food, txRepo.suggestCategory("  blue tokai"))
        txRepo.save(txRepo.get(id)!!.copy(categoryId = coffee))
        assertEquals(coffee, txRepo.suggestCategory("BLUE TOKAI"))
        txRepo.save(tx(700, 20261209, null, type = TransactionType.TRANSFER, merchant = "Self"))
        assertNull(txRepo.suggestCategory("Self"))
        assertFalse(db.merchantRuleDao().get("blue tokai")!!.hits > 1)
    }
}
