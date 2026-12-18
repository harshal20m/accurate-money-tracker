package com.androidwalesir.accuratemoneytracker.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock

@RunWith(RobolectricTestRunner::class)
class AccountDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var accounts: AccountRepository
    private lateinit var categories: CategoryRepository

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        accounts = AccountRepository(db.accountDao(), Clock.systemUTC())
        categories = CategoryRepository(db, db.categoryDao())
    }

    @After fun tearDown() = db.close()

    private fun account(name: String, currency: String = "INR", opening: Long = 0) = AccountEntity(
        name = name, type = AccountType.BANK, currency = currency, openingBalanceMinor = opening,
        color = 0, icon = "🏦", createdAt = 0, updatedAt = 0,
    )

    private fun tx(type: TransactionType, amount: Long, from: Long, to: Long? = null, toAmount: Long? = null, deleted: Boolean = false) =
        TransactionEntity(
            type = type, amountMinor = amount, currency = "INR", accountId = from, toAccountId = to, toAmountMinor = toAmount,
            dateTime = 0, zoneId = "UTC", localDate = 20261218, createdAt = 0, updatedAt = 0, isDeleted = deleted,
        )

    @Test fun balanceIncludesAllMovementsAndIgnoresDeleted() = runTest {
        val a = accounts.save(account("Bank", opening = 100_000))
        val b = accounts.save(account("Wallet", currency = "USD"))
        val dao = db.transactionDao()
        dao.insert(tx(TransactionType.INCOME, 50_000, a))
        dao.insert(tx(TransactionType.EXPENSE, 20_000, a))
        dao.insert(tx(TransactionType.EXPENSE, 99_999, a, deleted = true))
        // cross-currency transfer: 8,300 INR out, 100 USD in
        dao.insert(tx(TransactionType.TRANSFER, 830_000, a, to = b, toAmount = 10_000))

        val list = accounts.observeWithBalances().first().associateBy { it.account.id }
        assertEquals(100_000 + 50_000 - 20_000 - 830_000L, list.getValue(a).balanceMinor)
        assertEquals(10_000L, list.getValue(b).balanceMinor)
    }

    @Test fun accountsWithTransactionsCannotBeDeletedOnlyArchived() = runTest {
        val a = accounts.save(account("Bank"))
        val empty = accounts.save(account("Empty"))
        db.transactionDao().insert(tx(TransactionType.EXPENSE, 100, a))
        assertFalse(accounts.delete(a))
        assertTrue(accounts.delete(empty))
        accounts.setArchived(a, true)
        assertTrue(accounts.observeWithBalances().first().isEmpty())
        assertEquals(1, accounts.observeWithBalances(includeArchived = true).first().size)
    }

    @Test fun seedingIsIdempotentAndHierarchical() = runTest {
        categories.seedDefaultsIfEmpty("IN")
        val first = categories.observeAll().first()
        categories.seedDefaultsIfEmpty("IN")
        assertEquals(first.size, categories.observeAll().first().size)
        val food = first.single { it.nameResKey == "food" }
        assertTrue(first.any { it.parentId == food.id && it.nameResKey == "groceries" })
        assertTrue(first.any { it.type == CategoryType.INCOME && it.nameResKey == "salary" })
    }

    @Test fun changingParentTypeMovesChildren() = runTest {
        categories.seedDefaultsIfEmpty("US")
        val food = categories.observeAll().first().single { it.nameResKey == "food" }
        categories.save(food.copy(type = CategoryType.INCOME))
        val children = categories.observeAll().first().filter { it.parentId == food.id }
        assertTrue(children.isNotEmpty() && children.all { it.type == CategoryType.INCOME })
    }
}
