package com.androidwalesir.accuratemoneytracker.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.dao.FoundTotals
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendBorrowEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendDirection
import com.androidwalesir.accuratemoneytracker.data.db.entity.PersonEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.repo.SearchNames
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionFilter
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock

@RunWith(RobolectricTestRunner::class)
class TransactionRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: TransactionRepository
    private var bank = 0L
    private var usdCash = 0L
    private var food = 0L
    private var coffee = 0L
    private var salary = 0L

    @Before fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = TransactionRepository(db, db.transactionDao(), db.tagDao(), db.merchantRuleDao(), Clock.systemUTC())
        fun acc(n: String, c: String) = AccountEntity(name = n, type = AccountType.BANK, currency = c, color = 0, icon = "", createdAt = 0, updatedAt = 0)
        bank = db.accountDao().insert(acc("Bank", "INR"))
        usdCash = db.accountDao().insert(acc("Dollars", "USD"))
        food = db.categoryDao().insert(CategoryEntity(name = "Food", icon = "", color = 0, type = CategoryType.EXPENSE))
        coffee = db.categoryDao().insert(CategoryEntity(name = "Coffee", parentId = food, icon = "", color = 0, type = CategoryType.EXPENSE))
        salary = db.categoryDao().insert(CategoryEntity(name = "Salary", icon = "", color = 0, type = CategoryType.INCOME))
    }

    @After fun tearDown() = db.close()

    private fun tx(type: TransactionType, amount: Long, day: Int, base: Long?, cat: Long? = null, acct: Long = bank, note: String? = null, to: Long? = null) =
        TransactionEntity(type = type, amountMinor = amount, currency = "INR", accountId = acct, toAccountId = to, baseAmountMinor = base,
            categoryId = cat, note = note, dateTime = 0, zoneId = "UTC", localDate = day, createdAt = 0, updatedAt = 0)

    @Test fun dayTotalsInBaseExcludeTransfersDeletedAndUnconverted() = runTest {
        repo.save(tx(TransactionType.EXPENSE, 100, 20261218, 100, coffee))
        repo.save(tx(TransactionType.EXPENSE, 250, 20261218, 250, food))
        repo.save(tx(TransactionType.INCOME, 5000, 20261218, 5000, salary))
        repo.save(tx(TransactionType.EXPENSE, 999, 20261218, null, food, acct = usdCash)) // unconverted
        repo.save(tx(TransactionType.TRANSFER, 700, 20261218, 700, to = usdCash))
        val gone = repo.save(tx(TransactionType.EXPENSE, 10_000, 20261218, 10_000, food))
        repo.delete(gone)
        repo.save(tx(TransactionType.EXPENSE, 1, 20261231, 1, food))

        val totals = repo.observeDayTotals(20261201, 20261220).first().single()
        assertEquals(350L, totals.expenseMinor)
        assertEquals(5000L, totals.incomeMinor)
        assertEquals(1, totals.unconverted)
        assertEquals(5, totals.count)

        repo.restore(gone)
        assertEquals(10_350L, repo.observeDayTotals(20261218, 20261218).first().single().expenseMinor)
    }

    @Test fun monthTotalsForThePicker() = runTest {
        repo.save(tx(TransactionType.EXPENSE, 100, 20261130, 100, food))
        repo.save(tx(TransactionType.EXPENSE, 250, 20261201, 250, food))
        repo.save(tx(TransactionType.INCOME, 5000, 20261231, 5000, salary))
        repo.delete(repo.save(tx(TransactionType.EXPENSE, 9, 20261005, 9, food)))
        val m = repo.observeMonthTotals().first()
        assertEquals("months with only deleted entries are left out", listOf(202611, 202612), m.map { it.month })
        assertEquals(listOf(250L, 5000L, 2L), m[1].let { listOf(it.expenseMinor, it.incomeMinor, it.count.toLong()) })
    }

    @Test fun dayRowsCarryNames() = runTest {
        repo.save(tx(TransactionType.TRANSFER, 700, 20261218, 700, to = usdCash))
        val row = repo.observeDay(20261218).first().single()
        assertEquals("Bank", row.accountName)
        assertEquals("Dollars", row.toAccountName)
        assertEquals("USD", row.toCurrency)
    }

    @Test fun searchFilters() = runTest {
        repo.save(tx(TransactionType.EXPENSE, 100, 20261201, 100, coffee, note = "Latte"), listOf("work", "Morning"))
        repo.save(tx(TransactionType.EXPENSE, 200, 20261210, 200, food, note = "Dinner"))
        repo.save(tx(TransactionType.INCOME, 300, 20261215, 300, salary))
        repo.save(tx(TransactionType.EXPENSE, 400, 20261216, null, food, acct = usdCash))

        suspend fun n(f: TransactionFilter) = repo.search(f).first().size
        assertEquals(4, n(TransactionFilter()))
        assertEquals(1, n(TransactionFilter(text = "latte")))
        assertEquals(1, n(TransactionFilter(text = "coffee"))) // category name
        assertEquals(3, n(TransactionFilter(categoryIds = setOf(food)))) // includes subcategory
        assertEquals(1, n(TransactionFilter(types = setOf(TransactionType.INCOME))))
        assertEquals(1, n(TransactionFilter(accountIds = setOf(usdCash))))
        assertEquals(2, n(TransactionFilter(fromDay = 20261210, toDay = 20261215)))
        assertEquals(1, n(TransactionFilter(tag = "WORK")))
        assertEquals(listOf("Morning", "work"), repo.tagsFor(repo.search(TransactionFilter(tag = "work")).first().single().tx.id))
    }

    @Test fun searchFindsWhatAnEntryShows() = runTest {
        // A built-in category is a key in the table; only the screen knows what it's called.
        val rides = db.categoryDao().insert(CategoryEntity(name = "public_transport", nameResKey = "public_transport", icon = "", color = 0, type = CategoryType.EXPENSE))
        val trip = db.projectDao().insert(ProjectEntity(name = "Goa trip", type = ProjectType.TRIP, icon = "", color = 0, startDate = 20261201, createdAt = 0, updatedAt = 0))
        val raj = db.lendDao().insertPerson(PersonEntity(name = "Raj"))
        val loan = db.lendDao().insertLoan(LendBorrowEntity(personId = raj, direction = LendDirection.LENT, amountMinor = 40_000, currency = "INR", localDate = 20261203))
        val metro = repo.save(tx(TransactionType.EXPENSE, 3_200, 20261201, 3_200, rides, note = "Metro"))
        val hotel = repo.save(tx(TransactionType.EXPENSE, 125_050, 20261202, 125_050, food, note = "Hotel 100%").copy(projectId = trip), listOf("Beach holiday"))
        val lent = repo.save(tx(TransactionType.EXPENSE, 40_000, 20261203, 40_000, note = "Dinner").copy(lendBorrowId = loan))
        val yen = repo.save(tx(TransactionType.EXPENSE, 1_250, 20261204, null, coffee, acct = usdCash).copy(currency = "JPY"))
        val moved = repo.save(tx(TransactionType.TRANSFER, 700_000, 20261205, 700_000, to = usdCash))
        val names = SearchNames(mapOf(rides to "सार्वजनिक परिवहन", food to "Food & drink", coffee to "Coffee"))

        suspend fun ids(text: String, n: SearchNames = names) = repo.search(TransactionFilter(text = text), n).first().map { it.tx.id }
        assertEquals("the name on screen, in any language", listOf(metro), ids("परिवहन"))
        assertEquals("a main category and what is below it", listOf(yen, hotel), ids("food & drink"))
        assertEquals("a person", listOf(lent), ids("raj"))
        assertEquals("every word, in any order", listOf(lent), ids("dinner raj"))
        assertEquals("but each of them", emptyList<Long>(), ids("raj hotel"))
        assertEquals("a project", listOf(hotel), ids("goa"))
        assertEquals("a tag without its sign", listOf(hotel), ids("holiday"))
        assertEquals("where a transfer went", listOf(moved), ids("dollars").filter { it == moved })
        assertEquals("an amount, whatever decimals the currency has", listOf(yen, hotel), ids("1,250"))
        assertEquals(listOf(hotel), ids("1250.5"))
        assertEquals(listOf(hotel), ids("1.250,50", names.copy(decimal = ',')))
        assertEquals("a % is no wildcard", listOf(hotel), ids("100%"))
        assertEquals(emptyList<Long>(), ids("m_tro"))
        assertEquals("a tag while it's being typed", listOf(hotel), repo.search(TransactionFilter(tag = "beach h")).first().map { it.tx.id })

        assertEquals("loans and transfers are found but don't count", FoundTotals(5, 128_250, 0), repo.searchTotals(TransactionFilter(), names).first())
        assertEquals(FoundTotals(1, 3_200, 0), repo.searchTotals(TransactionFilter(text = "metro"), names).first())
        assertEquals(2, repo.search(TransactionFilter(), limit = 2).first().size)
    }

    @Test fun recentCategoriesNewestFirst() = runTest {
        repo.save(tx(TransactionType.EXPENSE, 1, 20261201, 1, food))
        Thread.sleep(5)
        repo.save(tx(TransactionType.EXPENSE, 1, 20261201, 1, coffee))
        assertEquals(listOf(coffee, food), repo.observeRecentCategoryIds(TransactionType.EXPENSE).first())
    }
}
