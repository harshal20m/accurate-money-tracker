package com.androidwalesir.accuratemoneytracker.ui.feature.smartadd

import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetPeriod
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.BudgetRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.domain.BuildResult
import com.androidwalesir.accuratemoneytracker.domain.ChatCommands.Which
import com.androidwalesir.accuratemoneytracker.domain.TransactionBuilder
import com.androidwalesir.accuratemoneytracker.domain.TransactionInput
import com.androidwalesir.accuratemoneytracker.importer.Amounts
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** A change the user asked for in words, shown to them before it happens. */
sealed interface PendingChange {
    data class DeleteEntry(val row: TransactionRow) : PendingChange
    data class DeleteEntries(val rows: List<TransactionRow>) : PendingChange
    data class ChangeEntry(val row: TransactionRow, val amount: Money?, val date: LocalDate?, val category: CategoryEntity?) : PendingChange
    data class SetBudget(val money: Money, val category: CategoryEntity?, val before: Money?, val weekly: Boolean = false) : PendingChange
    data class SetReminder(val on: Boolean, val minuteOfDay: Int) : PendingChange
}

/** Finds the entry a command means and carries out confirmed changes. Every change returns its undo. */
class ChatCommandRunner @Inject constructor(
    private val transactions: TransactionRepository,
    private val budgets: BudgetRepository,
    private val prefs: UserPrefsRepository,
    private val clock: Clock,
) {
    /**
     * The newest entry that fits. [categoriesOf] looks up the categories a word covers (with subcategories).
     * Loan payments are left alone: they belong to their loan.
     */
    suspend fun find(which: Which, categoriesOf: (String) -> Set<Long>): TransactionRow? {
        val today = LocalDate.now(clock)
        return transactions.rowsBetween(today.minusDays(DAYS_BACK), today.plusDays(31)).asSequence()
            .filter { it.tx.lendBorrowId == null }
            .filter { which.income == null || it.tx.type == if (which.income) TransactionType.INCOME else TransactionType.EXPENSE }
            .filter { which.date == null || it.tx.localDate == DayKey.of(which.date) }
            .filter { which.amount == null || Money(it.tx.amountMinor, CurrencyCode(it.tx.currency)).toMajor().compareTo(which.amount) == 0 }
            .filter { r -> which.words.all { matches(r, it, categoriesOf(it)) } }
            .maxWithOrNull(compareBy({ it.tx.createdAt }, { it.tx.id }))
    }

    /** The word is in the note or merchant, or names the entry's category. */
    fun matches(r: TransactionRow, word: String, categories: Set<Long>): Boolean =
        listOfNotNull(r.tx.merchant, r.tx.note).any { it.contains(word, ignoreCase = true) } || r.tx.categoryId in categories

    fun money(amount: BigDecimal, currency: CurrencyCode): Money? =
        runCatching { Money(Amounts.toMinor(amount, currency.minorUnits), currency) }.getOrNull()?.takeIf { it.minor > 0 }

    suspend fun budget(category: CategoryEntity?, weekly: Boolean = false): BudgetEntity? =
        budgets.observeAll().first().firstOrNull { it.period == (if (weekly) BudgetPeriod.WEEKLY else BudgetPeriod.MONTHLY) && it.categoryId == category?.id }

    /** Carries out [c] after the user said yes. Returns how to take it back, or null when it couldn't be done. */
    suspend fun apply(c: PendingChange): (suspend () -> Unit)? = when (c) {
        is PendingChange.DeleteEntry -> {
            transactions.delete(c.row.tx.id)
            suspend { transactions.restore(c.row.tx.id) }
        }
        is PendingChange.DeleteEntries -> {
            c.rows.forEach { transactions.delete(it.tx.id) }
            suspend { c.rows.forEach { transactions.restore(it.tx.id) } }
        }
        is PendingChange.ChangeEntry -> change(c)
        is PendingChange.SetBudget -> {
            val old = budget(c.category, c.weekly)
            val id = budgets.save(old?.copy(amountMinor = c.money.minor, isActive = true) ?: BudgetEntity(categoryId = c.category?.id, amountMinor = c.money.minor, period = if (c.weekly) BudgetPeriod.WEEKLY else BudgetPeriod.MONTHLY))
            suspend { if (old != null) budgets.save(old) else budgets.delete(id); Unit }
        }
        is PendingChange.SetReminder -> {
            val old = prefs.prefs.first().reminder
            prefs.updateReminder { it.copy(enabled = c.on, minuteOfDay = c.minuteOfDay) }
            suspend { prefs.updateReminder { old } }
        }
        // Saved by [MakeRunner].
        is NewThing -> null
    }

    private suspend fun change(c: PendingChange.ChangeEntry): (suspend () -> Unit)? {
        val old = transactions.get(c.row.tx.id)?.takeIf { !it.isDeleted && it.type != TransactionType.TRANSFER } ?: return null
        val tags = transactions.tagsFor(old.id)
        val zone = runCatching { ZoneId.of(old.zoneId) }.getOrDefault(ZoneId.systemDefault())
        val currency = CurrencyCode(old.currency)
        val input = TransactionInput(
            id = old.id, type = old.type, amount = c.amount ?: Money(old.amountMinor, currency), accountId = old.accountId,
            rateToBase = old.fxRate?.toBigDecimalOrNull(), categoryId = c.category?.id ?: old.categoryId, note = old.note, merchant = old.merchant,
            paymentMode = old.paymentMode, date = c.date ?: DayKey.toDate(old.localDate), time = Instant.ofEpochMilli(old.dateTime).atZone(zone).toLocalTime(),
            createdAt = old.createdAt, projectId = old.projectId,
        )
        val base = prefs.prefs.first().baseCurrency ?: currency
        val built = TransactionBuilder.build(input, base, zone, ZonedDateTime.now(clock.withZone(zone))) as? BuildResult.Ok ?: return null
        transactions.save(
            built.entity.copy(source = old.source, recurringRuleId = old.recurringRuleId, importBatchId = old.importBatchId, attachmentUri = old.attachmentUri), tags,
        )
        return { transactions.save(old, tags); Unit }
    }

    private companion object { const val DAYS_BACK = 120L }
}
