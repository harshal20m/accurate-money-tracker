package com.androidwalesir.accuratemoneytracker.data.repo

import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.domain.SplitMath
import com.androidwalesir.accuratemoneytracker.domain.Split
import androidx.room.withTransaction
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.AppDatabase
import com.androidwalesir.accuratemoneytracker.data.db.dao.HabitDao
import com.androidwalesir.accuratemoneytracker.data.db.dao.LendDao
import com.androidwalesir.accuratemoneytracker.data.db.dao.LoanRow
import com.androidwalesir.accuratemoneytracker.data.db.dao.ProjectDao
import com.androidwalesir.accuratemoneytracker.data.db.dao.ProjectSummary
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionDao
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitCheckinEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitResult
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendBorrowEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendDirection
import com.androidwalesir.accuratemoneytracker.data.db.entity.PersonEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectStatus
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.domain.BuildResult
import com.androidwalesir.accuratemoneytracker.domain.HabitEvaluator
import com.androidwalesir.accuratemoneytracker.domain.HabitProgress
import com.androidwalesir.accuratemoneytracker.domain.LoanMath
import com.androidwalesir.accuratemoneytracker.domain.TransactionBuilder
import com.androidwalesir.accuratemoneytracker.domain.TransactionInput
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProjectRepository @Inject constructor(
    private val dao: ProjectDao,
    private val tx: TransactionDao,
    private val clock: Clock,
) {
    fun observeSummaries(): Flow<List<ProjectSummary>> = dao.observeSummaries()
    fun observeAll(): Flow<List<ProjectEntity>> = dao.observeAll()
    fun observeCount(): Flow<Int> = dao.observeCount()
    fun observe(id: Long): Flow<ProjectEntity?> = dao.observe(id)
    fun observeTransactions(id: Long): Flow<List<TransactionRow>> = tx.observeByProject(id)
    suspend fun rows(id: Long) = tx.rowsForProject(id)
    suspend fun get(id: Long) = dao.get(id)
    suspend fun activeOn(day: LocalDate) = dao.activeOn(DayKey.of(day))

    suspend fun save(p: ProjectEntity): Long {
        val now = clock.millis()
        return if (p.id == 0L) dao.insert(p.copy(createdAt = now, updatedAt = now))
        else { dao.update(p.copy(updatedAt = now)); p.id }
    }

    suspend fun setStatus(id: Long, status: ProjectStatus) {
        val p = dao.get(id) ?: return
        dao.update(p.copy(status = status, updatedAt = clock.millis()))
    }

    /** Deleting a project only ungroups its transactions; they stay in the calendar and accounts. */
    suspend fun delete(id: Long) = dao.delete(id)

    /** A new active project with the same settings and no transactions ("use as a template"). */
    suspend fun duplicate(id: Long, name: String, start: LocalDate): Long? {
        val p = dao.get(id) ?: return null
        val length = p.endDate?.let { java.time.temporal.ChronoUnit.DAYS.between(DayKey.toDate(p.startDate), DayKey.toDate(it)) }
        return save(
            p.copy(
                id = 0, name = name, status = ProjectStatus.ACTIVE,
                startDate = DayKey.of(start), endDate = length?.let { DayKey.of(start.plusDays(it)) },
            )
        )
    }

    suspend fun candidates(projectId: Long, range: DateRange) = tx.candidatesForProject(projectId, range.startKey, range.endKey)
    suspend fun assign(ids: List<Long>, projectId: Long?) { if (ids.isNotEmpty()) tx.setProject(ids, projectId, clock.millis()) }
}

/** An entry that belongs to a loan with [person]: it [opens] the loan, or pays something back. */
data class LoanLink(val person: String, val opens: Boolean)

@Singleton
class LendRepository @Inject constructor(
    private val db: AppDatabase,
    private val dao: LendDao,
    private val tx: TransactionDao,
    private val transactions: TransactionRepository,
    private val prefs: UserPrefsRepository,
    private val clock: Clock,
) {
    fun observeLoans(): Flow<List<LoanRow>> = dao.observeLoans()
    fun observePeople(): Flow<List<PersonEntity>> = dao.observePeople()
    fun observePayments(loanId: Long): Flow<List<TransactionRow>> = tx.observeByLoan(loanId)
    suspend fun loan(id: Long) = dao.loanRow(id)
    suspend fun person(id: Long) = dao.person(id)
    suspend fun due(day: LocalDate) = dao.due(DayKey.of(day))

    /**
     * Records a loan. With [accountId], the money leaving (LENT) or arriving (BORROWED) is also recorded as
     * a payment in that account, so its balance stays right. The account must be in the loan's currency.
     */
    suspend fun createLoan(
        personName: String,
        direction: LendDirection,
        amount: Money,
        date: LocalDate,
        dueDate: LocalDate?,
        note: String?,
        accountId: Long?,
        splitTxId: Long? = null,
    ): Long = db.withTransaction {
        val name = personName.trim()
        val personId = dao.personByName(name)?.id ?: dao.insertPerson(PersonEntity(name = name))
        val id = dao.insertLoan(
            LendBorrowEntity(
                personId = personId, direction = direction, amountMinor = amount.minor, currency = amount.currency.code,
                localDate = DayKey.of(date), dueDate = dueDate?.let(DayKey::of), note = note?.trim()?.ifEmpty { null }, splitTxId = splitTxId,
            )
        )
        if (accountId != null) payment(id, LoanMath.openingType(direction), amount, accountId, date, note)
        id
    }

    /**
     * Saves the user's own share [tx] of a split bill, and what the others owe (or, when a friend paid, what the user
     * owes them) as loans. The loans' payments go through the same account, so its balance moves by the whole bill,
     * or not at all when a friend paid. [total] must give valid shares.
     */
    suspend fun saveSplit(tx: TransactionEntity, tagNames: List<String>, total: Money, split: Split, label: String?): Long = db.withTransaction {
        val debts = requireNotNull(SplitMath.debts(total.minor, split)) { "shares don't add up" }
        val id = transactions.save(tx, tagNames)
        val direction = if (split.paidBy == null) LendDirection.LENT else LendDirection.BORROWED
        debts.forEach { (name, minor) -> createLoan(name, direction, Money(minor, total.currency), DayKey.toDate(tx.localDate), null, label, tx.accountId, id) }
        id
    }

    suspend fun splitWith(txId: Long): List<String> = dao.splitWith(txId)

    suspend fun updateLoan(l: LendBorrowEntity) {
        dao.updateLoan(l)
        syncStatus(l.id)
    }

    /** "Settle up": records a repayment in [accountId] and updates the loan's status. Returns the payment's id. */
    suspend fun settle(loanId: Long, amount: Money, accountId: Long, date: LocalDate, note: String? = null): Long? {
        val loan = dao.loan(loanId) ?: return null
        val id = payment(loanId, LoanMath.settlementType(loan.direction), amount, accountId, date, note)
        syncStatus(loanId)
        return id
    }

    /** Several loans of one person at once, see [LoanMath.allocate]. Returns the way back. */
    suspend fun settleAll(parts: List<Pair<Long, Long>>, currency: CurrencyCode, accountId: Long, date: LocalDate): suspend () -> Unit {
        val ids = db.withTransaction { parts.mapNotNull { (loan, minor) -> settle(loan, Money(minor, currency), accountId, date, dao.loan(loan)?.note) } }
        return {
            ids.forEach { transactions.delete(it) }
            parts.forEach { syncStatus(it.first) }
        }
    }

    private suspend fun payment(loanId: Long, type: TransactionType, amount: Money, accountId: Long, date: LocalDate, note: String?): Long? {
        val base = prefs.prefs.first().baseCurrency ?: amount.currency
        val zone = clock.zone
        val input = TransactionInput(
            type = type, amount = amount, accountId = accountId, date = date, note = note, lendBorrowId = loanId,
        )
        val built = TransactionBuilder.build(input, base, zone, ZonedDateTime.now(clock.withZone(zone)))
        return if (built is BuildResult.Ok) transactions.save(built.entity) else null
    }

    /** What an entry has to do with a loan; null for all others. */
    suspend fun linkOf(entry: TransactionEntity): LoanLink? {
        val row = entry.lendBorrowId?.let { dao.loanRow(it) } ?: return null
        return LoanLink(row.personName, opens = dao.openingEntry(row.loan.id) == entry.id)
    }

    /** An entry of a loan was corrected. If it's the one that recorded the loan, the loan follows, so both keep saying the same. */
    suspend fun corrected(before: TransactionEntity, after: TransactionEntity) {
        val id = after.lendBorrowId ?: return
        db.withTransaction {
            val loan = dao.loan(id) ?: return@withTransaction
            if (dao.openingEntry(id) == after.id) dao.updateLoan(
                loan.copy(amountMinor = after.amountMinor, localDate = after.localDate, note = if (loan.note == before.note) after.note else loan.note)
            )
            syncStatus(id)
        }
    }

    /** Stores OPEN / PARTIAL / SETTLED from the linked payments (the displayed state is always computed live). */
    suspend fun syncStatus(loanId: Long) {
        val row = dao.loanRow(loanId) ?: return
        val status = LoanMath.status(row.loan.amountMinor, row.settledMinor)
        if (status != row.loan.status) dao.setStatus(loanId, status)
    }

    suspend fun syncAll() = dao.allIds().forEach { syncStatus(it) }

    /** Takes settled loans off the list (or puts them back). The accounts don't change: what was paid stays paid. */
    suspend fun setRemoved(ids: List<Long>, removed: Boolean) = dao.setRemoved(ids, removed)

    /** Deletes the loan and moves its payments to the trash (they would be meaningless on their own). */
    suspend fun deleteLoan(id: Long) = db.withTransaction {
        val personId = dao.loan(id)?.personId
        dao.deletePayments(id, clock.millis())
        dao.deleteLoan(id)
        if (personId != null && dao.loanCount(personId) == 0) dao.deletePerson(personId)
    }

    suspend fun renamePerson(id: Long, name: String) {
        val p = dao.person(id) ?: return
        dao.updatePerson(p.copy(name = name.trim()))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class HabitRepository @Inject constructor(
    private val dao: HabitDao,
    private val stats: StatsRepository,
    private val tx: TransactionDao,
    private val prefs: UserPrefsRepository,
    private val clock: Clock,
) {
    suspend fun get(id: Long) = dao.get(id)
    suspend fun save(h: HabitEntity): Long {
        val habit = if (h.id == 0L) h.copy(createdAt = clock.millis()) else h
        return dao.upsert(habit).let { if (habit.id != 0L) habit.id else it }
    }
    suspend fun delete(id: Long) = dao.delete(id)
    suspend fun active() = dao.active()

    /** Sets (or clears, with null) a manual check-in for the period starting on [periodStart]. */
    suspend fun checkIn(habitId: Long, periodStart: LocalDate, result: HabitResult?) {
        if (result == null) dao.clearCheckin(habitId, DayKey.of(periodStart))
        else dao.putCheckin(HabitCheckinEntity(habitId, DayKey.of(periodStart), result))
    }

    fun observeProgress(): Flow<List<HabitProgress>> = prefs.prefs.map { BudgetRepository.firstDay(it) }.flatMapLatest { firstDay ->
        val today = LocalDate.now(clock)
        val start = HabitEvaluator.windowStart(today, firstDay)
        // Loan payments are excluded by the stats query; projects marked "exclude" are still spending here.
        val window = DateRange(start, today)
        combine(
            dao.observeActive(),
            dao.observeCheckins(DayKey.of(start)),
            stats.observe(StatsFilter(window, includeExcludedProjects = true)),
            tx.observeLoggedDays(DayKey.of(start), DayKey.of(today)),
        ) { habits, checkins, rows, logged ->
            val loggedSet = logged.toSet()
            habits.map { HabitEvaluator.progress(it, today, firstDay, ZoneId.systemDefault(), rows, loggedSet, checkins) }
        }
    }

    suspend fun progressNow(): List<HabitProgress> = observeProgress().first()
}
