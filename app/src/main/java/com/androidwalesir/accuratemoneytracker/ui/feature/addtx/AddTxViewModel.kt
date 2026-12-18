package com.androidwalesir.accuratemoneytracker.ui.feature.addtx

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.core.locale.RegionDefaults
import com.androidwalesir.accuratemoneytracker.core.money.AmountParser
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.KeypadExpression
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.domain.BuildResult
import com.androidwalesir.accuratemoneytracker.domain.QuickEntryParser
import com.androidwalesir.accuratemoneytracker.domain.TransactionBuilder
import com.androidwalesir.accuratemoneytracker.domain.TransactionInput
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import com.androidwalesir.accuratemoneytracker.data.repo.FxRepository
import com.androidwalesir.accuratemoneytracker.data.repo.RecurringRepository
import com.androidwalesir.accuratemoneytracker.domain.FxRates
import com.androidwalesir.accuratemoneytracker.work.WorkScheduler
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject

/** What opened the sheet. */
data class AddRequest(
    val txId: Long = 0,
    val date: LocalDate? = null,
    val type: TransactionType = TransactionType.EXPENSE,
    val accountId: Long? = null,
    /** Copy this transaction into a new one dated today. */
    val duplicateOf: Long = 0,
    /** Prefill from a recurring rule (a bill reminder tap). */
    val ruleId: Long = 0,
)

data class AddTxForm(
    val visible: Boolean = false,
    val ready: Boolean = false,
    val id: Long = 0,
    val type: TransactionType = TransactionType.EXPENSE,
    val expr: String = "",
    val accountId: Long = 0,
    val toAccountId: Long? = null,
    val toAmountText: String = "",
    val rateText: String = "",
    val categoryId: Long? = null,
    val date: LocalDate = LocalDate.now(),
    val time: LocalTime? = null,
    val note: String = "",
    val merchant: String = "",
    val paymentMode: String? = null,
    val tagsText: String = "",
    val createdAt: Long = 0,
    val showMore: Boolean = false,
    val error: BuildResult.Error? = null,
)

/** Data the sheet needs besides the form. */
data class AddTxRefs(
    val accounts: List<AccountEntity> = emptyList(),
    /** Categories for the current type, recently used first. */
    val categories: List<CategoryEntity> = emptyList(),
    val baseCurrency: CurrencyCode? = null,
    val paymentModes: List<String> = emptyList(),
    /** Optional ECB reference rates, only to suggest a rate; null when the setting is off. */
    val fx: FxRates? = null,
)

sealed interface AddTxEvent {
    data class Deleted(val id: Long) : AddTxEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AddTxViewModel @Inject constructor(
    private val txRepo: TransactionRepository,
    private val accountRepo: AccountRepository,
    private val categoryRepo: CategoryRepository,
    private val prefs: UserPrefsRepository,
    private val recurring: RecurringRepository,
    private val scheduler: WorkScheduler,
    fx: FxRepository,
    private val clock: Clock,
) : ViewModel() {
    private var suggestJob: Job? = null

    private val _form = MutableStateFlow(AddTxForm())
    val form = _form.asStateFlow()

    private val events = Channel<AddTxEvent>(Channel.BUFFERED)
    val eventFlow = events.receiveAsFlow()

    private val txTypeFlow = _form.map { if (it.type == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE }
        .distinctUntilChanged()

    val refs: StateFlow<AddTxRefs> = combine(
        accountRepo.observeActive(),
        txTypeFlow.flatMapLatest { t ->
            val catType = if (t == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
            combine(categoryRepo.observeAll(), txRepo.observeRecentCategoryIds(t)) { all, recent ->
                val ofType = all.filter { it.type == catType }
                val byId = ofType.associateBy { it.id }
                val recentCats = recent.mapNotNull(byId::get)
                // Then the rest in tree order: each parent followed by its children.
                val tree = ofType.filter { it.parentId == null }.flatMap { p -> listOf(p) + ofType.filter { it.parentId == p.id } }
                recentCats + tree.filterNot { it in recentCats }
            }
        },
        prefs.prefs,
        fx.latest,
    ) { accounts, cats, p, rates ->
        AddTxRefs(accounts, cats, p.baseCurrency, RegionDefaults.paymentModesFor(p.region), rates)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AddTxRefs())

    fun open(req: AddRequest) {
        _form.value = AddTxForm(visible = true, ready = false)
        viewModelScope.launch {
            val p = prefs.prefs.first()
            val accounts = accountRepo.observeActive().first()
            val defaultAccount = req.accountId
                ?: p.lastUsedAccountId?.takeIf { id -> accounts.any { it.id == id } }
                ?: accounts.firstOrNull()?.id ?: 0
            val sourceId = if (req.txId != 0L) req.txId else req.duplicateOf
            val src = if (sourceId != 0L) txRepo.get(sourceId) else null
            val rule = if (req.ruleId != 0L) recurring.get(req.ruleId) else null
            _form.value = if (rule != null) {
                AddTxForm(
                    visible = true, ready = true,
                    type = rule.type,
                    expr = plain(Money(rule.amountMinor, CurrencyCode(rule.currency))),
                    accountId = rule.accountId.takeIf { id -> accounts.any { it.id == id } } ?: defaultAccount,
                    categoryId = rule.categoryId,
                    date = req.date ?: LocalDate.now(clock),
                    note = rule.note.orEmpty(),
                    merchant = rule.merchant.orEmpty(),
                    showMore = !rule.note.isNullOrEmpty() || !rule.merchant.isNullOrEmpty(),
                )
            } else if (src != null) {
                val editing = req.txId != 0L
                val zoned = Instant.ofEpochMilli(src.dateTime).atZone(ZoneId.of(src.zoneId))
                val toCurrency = src.toAccountId?.let { accountRepo.get(it) }?.currency?.let(::CurrencyCode)
                AddTxForm(
                    visible = true, ready = true,
                    id = if (editing) src.id else 0,
                    type = src.type,
                    expr = plain(Money(src.amountMinor, CurrencyCode(src.currency))),
                    accountId = src.accountId,
                    toAccountId = src.toAccountId,
                    toAmountText = if (src.toAmountMinor != null && toCurrency != null) plain(Money(src.toAmountMinor, toCurrency)) else "",
                    rateText = if (src.type != TransactionType.TRANSFER) src.fxRate.orEmpty() else "",
                    categoryId = src.categoryId,
                    date = if (editing) DayKey.toDate(src.localDate) else LocalDate.now(clock),
                    time = if (editing) zoned.toLocalTime() else null,
                    note = src.note.orEmpty(),
                    merchant = src.merchant.orEmpty(),
                    paymentMode = src.paymentMode,
                    tagsText = txRepo.tagsFor(src.id).joinToString(", "),
                    createdAt = if (editing) src.createdAt else 0,
                    showMore = !src.note.isNullOrEmpty() || !src.merchant.isNullOrEmpty(),
                )
            } else {
                AddTxForm(
                    visible = true, ready = true, type = req.type, accountId = defaultAccount,
                    date = req.date ?: LocalDate.now(clock),
                )
            }
        }
    }

    private fun plain(m: Money) = m.toMajor().stripTrailingZeros().toPlainString()

    fun close() = _form.update { it.copy(visible = false) }
    fun update(f: (AddTxForm) -> AddTxForm) = _form.update { f(it).copy(error = null) }

    fun setType(t: TransactionType) = update {
        it.copy(
            type = t,
            categoryId = if (t == it.type) it.categoryId else null,
            toAccountId = if (t == TransactionType.TRANSFER) it.toAccountId else null,
        )
    }

    /** Merchant typed: if no category is chosen yet, pick the one learned for this merchant. */
    fun setMerchant(v: String) {
        update { it.copy(merchant = v) }
        suggestJob?.cancel()
        if (_form.value.categoryId != null || v.isBlank() || _form.value.type == TransactionType.TRANSFER) return
        suggestJob = viewModelScope.launch {
            delay(300)
            val id = txRepo.suggestCategory(v) ?: return@launch
            if (refs.value.categories.none { it.id == id }) return@launch // other type or archived
            _form.update { if (it.categoryId == null && it.merchant == v) it.copy(categoryId = id) else it }
        }
    }

    fun currencyOf(accountId: Long?): CurrencyCode? =
        refs.value.accounts.firstOrNull { it.id == accountId }?.currency?.let(::CurrencyCode)

    /** Keypad input; keeps the number of decimals within the currency's minor units. */
    fun key(k: Char) = update { f ->
        val minor = currencyOf(f.accountId)?.minorUnits ?: 2
        val e = f.expr
        val lastNumber = e.takeLastWhile { it.isDigit() || it == '.' }
        val next = when (k) {
            '⌫' -> e.dropLast(1)
            '.' -> when {
                minor == 0 || '.' in lastNumber -> e
                lastNumber.isEmpty() -> e + "0."
                else -> "$e."
            }
            in OPS -> when {
                e.isEmpty() -> e
                e.last() in OPS -> e.dropLast(1) + k
                else -> e + k
            }
            else -> when {
                '.' in lastNumber && lastNumber.substringAfter('.').length >= minor -> e
                lastNumber == "0" -> e.dropLast(1) + k
                e.length >= 24 -> e
                else -> e + k
            }
        }
        f.copy(expr = next)
    }

    fun clearAmount() = update { it.copy(expr = "") }

    /** Applies a quick entry like "250 coffee yesterday card". [names] are display names by category id. */
    fun applyQuick(text: String, names: Map<Long, String>) {
        if (text.isBlank()) return
        val cats = refs.value.categories.map { QuickEntryParser.NamedItem(it.id, listOfNotNull(names[it.id], it.name)) }
        val accts = refs.value.accounts.map { QuickEntryParser.AccountItem(it.id, it.name, it.type) }
        val r = QuickEntryParser.parse(text, LocalDate.now(clock), cats, accts)
        update { f ->
            val acc = r.accountId ?: f.accountId
            val minor = currencyOf(acc)?.minorUnits ?: 2
            f.copy(
                expr = r.amount?.setScale(minor, RoundingMode.HALF_EVEN)?.stripTrailingZeros()?.toPlainString() ?: f.expr,
                categoryId = r.categoryId ?: f.categoryId,
                accountId = acc,
                date = r.date ?: f.date,
                note = r.note ?: f.note,
            )
        }
    }

    fun save(decimalSeparator: Char) {
        val f = _form.value
        val currency = currencyOf(f.accountId)
        if (currency == null) { _form.update { it.copy(error = BuildResult.Error.ACCOUNT_REQUIRED) }; return }
        val base = refs.value.baseCurrency ?: currency
        val amount = KeypadExpression.evaluate(f.expr, currency) ?: Money.zero(currency)
        val toCurrency = currencyOf(f.toAccountId)
        val toAmount = if (f.type == TransactionType.TRANSFER && toCurrency != null && toCurrency != currency)
            (AmountParser.parse(f.toAmountText, toCurrency, decimalSeparator) as? AmountParser.Result.Ok)?.money ?: Money.zero(toCurrency)
        else null
        val input = TransactionInput(
            id = f.id,
            type = f.type,
            amount = amount,
            accountId = f.accountId,
            toAccountId = f.toAccountId,
            toAmount = toAmount,
            rateToBase = f.rateText.replace(',', '.').trim().toBigDecimalOrNull()?.takeIf { it > BigDecimal.ZERO },
            categoryId = f.categoryId,
            note = f.note,
            merchant = f.merchant,
            paymentMode = f.paymentMode,
            date = f.date,
            time = f.time,
            createdAt = f.createdAt,
        )
        val zone = ZoneId.systemDefault()
        when (val r = TransactionBuilder.build(input, base, zone, ZonedDateTime.now(clock.withZone(zone)))) {
            is BuildResult.Error -> _form.update { it.copy(error = r) }
            is BuildResult.Ok -> {
                _form.update { it.copy(visible = false) }
                viewModelScope.launch {
                    txRepo.save(r.entity, f.tagsText.split(','))
                    prefs.setLastUsedAccount(f.accountId)
                    scheduler.checkBudgetsSoon()
                }
            }
        }
    }

    fun delete() {
        val id = _form.value.id
        if (id == 0L) return
        _form.update { it.copy(visible = false) }
        deleteById(id)
    }

    /** Soft-deletes and emits an event so the UI can offer Undo. */
    fun deleteById(id: Long) {
        viewModelScope.launch {
            txRepo.delete(id)
            events.send(AddTxEvent.Deleted(id))
        }
    }

    fun restore(id: Long) {
        viewModelScope.launch { txRepo.restore(id) }
    }

    private companion object {
        val OPS = setOf(KeypadExpression.PLUS, KeypadExpression.MINUS, KeypadExpression.TIMES)
    }
}
