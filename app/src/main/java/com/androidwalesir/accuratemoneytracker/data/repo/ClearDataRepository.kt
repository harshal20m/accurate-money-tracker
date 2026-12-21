package com.androidwalesir.accuratemoneytracker.data.repo

import androidx.room.withTransaction
import com.androidwalesir.accuratemoneytracker.data.db.AppDatabase
import com.androidwalesir.accuratemoneytracker.data.db.dao.DayCount
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.domain.ClearData
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Deletes chosen days, or everything, for good. There is no undo: the screen says so and offers a backup first. */
@Singleton
class ClearDataRepository @Inject constructor(private val db: AppDatabase, private val prefs: UserPrefsRepository, private val clock: Clock) {
    private val dao get() = db.clearDao()

    fun observeDays(): Flow<List<DayCount>> = dao.observeDays()

    /** What clearing [days] (yyyyMMdd) would do. Changes nothing. */
    suspend fun plan(days: Set<Int>, openLoansToo: Boolean): ClearData.Plan {
        val visible = db.lendDao().observeLoans().first().map { it.loan.id }.toSet()
        return ClearData.plan(
            dao.entries().map { ClearData.Entry(it.id, it.day, it.type, it.amountMinor, it.toAmountMinor, it.accountId, it.toAccountId, it.loanId, it.isDeleted) },
            dao.loans().map { ClearData.Loan(it.id, it.localDate, it.amountMinor, it.direction, hidden = it.id !in visible) },
            days, openLoansToo,
        )
    }

    /** [keepBalances]: what the entries did to the accounts goes into their opening balances. */
    suspend fun clear(days: Set<Int>, openLoansToo: Boolean, keepBalances: Boolean): ClearData.Plan = db.withTransaction {
        val plan = plan(days, openLoansToo)
        val now = clock.millis()
        if (keepBalances) plan.moved.forEach { (account, minor) -> dao.addToOpening(account, minor, now) }
        // SQLite takes at most 999 values at once on older phones.
        plan.entryIds.chunked(500).forEach { dao.deleteEntries(it) }
        plan.loanIds.chunked(500).forEach { dao.deleteLoans(it) }
        days.chunked(500).forEach { dao.forgetMessages(it) }
        dao.deletePeopleWithoutLoans()
        dao.deleteEmptyImports()
        plan
    }

    /** The app as if it had just been installed: every table and setting. */
    suspend fun eraseEverything() {
        withContext(Dispatchers.IO) { db.clearAllTables() }
        prefs.eraseAll()
    }
}
