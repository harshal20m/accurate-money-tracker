package com.androidwalesir.accuratemoneytracker.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Card bills and balance corrections as the database works them out. */
@RunWith(RobolectricTestRunner::class)
class CardBillRepositoryTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build()
    private val clock = Clock.fixed(Instant.parse("2026-12-26T06:00:00Z"), ZoneOffset.UTC)
    private val repo = AccountRepository(db.accountDao(), clock)

    @After fun close() = db.close()

    private suspend fun account(name: String, type: AccountType, opening: Long = 0, statement: Int? = null, due: Int? = null) =
        repo.save(AccountEntity(name = name, type = type, currency = "INR", openingBalanceMinor = opening, statementDay = statement, dueDay = due, color = 0, icon = "💳", createdAt = 0, updatedAt = 0))

    private suspend fun entry(type: TransactionType, minor: Long, account: Long, day: LocalDate, to: Long? = null, deleted: Boolean = false) = db.transactionDao().insert(
        TransactionEntity(type = type, amountMinor = minor, currency = "INR", baseAmountMinor = minor, dateTime = 0, zoneId = "UTC", localDate = DayKey.of(day), accountId = account, toAccountId = to, isDeleted = deleted, createdAt = 0, updatedAt = 0),
    )

    @Test fun aCardsBillAndItsPayment() = runBlocking {
        val bank = account("Bank", AccountType.BANK, 100_000)
        val card = account("Card", AccountType.CREDIT_CARD, statement = 16, due = 5)
        account("No days", AccountType.CREDIT_CARD)
        entry(TransactionType.EXPENSE, 12_000, card, LocalDate.of(2026, 12, 16))
        entry(TransactionType.EXPENSE, 6_000, card, LocalDate.of(2026, 12, 17))
        entry(TransactionType.EXPENSE, 9_999, card, LocalDate.of(2026, 12, 18), deleted = true)
        repo.observeCardBills().first().let { assertEquals(setOf(card), it.keys); assertEquals(listOf(12_000L, 12_000L, 6_000L), it[card]!!.run { listOf(totalMinor, leftMinor, nextMinor) }) }
        assertNull(repo.lastPaidFrom(card))

        entry(TransactionType.TRANSFER, 12_000, bank, LocalDate.of(2026, 12, 26), to = card)
        val paid = repo.observeCardBills().first()[card]!!
        assertEquals(listOf(12_000L, 12_000L, 0L, 6_000L), listOf(paid.totalMinor, paid.paidMinor, paid.leftMinor, paid.nextMinor))
        assertEquals(bank, repo.lastPaidFrom(card))
    }

    @Test fun correctingABalanceAndBack() = runBlocking {
        val bank = account("Bank", AccountType.BANK, 100_000)
        entry(TransactionType.EXPENSE, 6_000, bank, LocalDate.of(2026, 12, 17))
        suspend fun balance() = repo.observeWithBalances().first().single().balanceMinor
        repo.shiftOpening(bank, -460); assertEquals(93_540L, balance())
        repo.shiftOpening(bank, 460); assertEquals(94_000L, balance())
    }
}
