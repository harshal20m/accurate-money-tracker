package com.androidwalesir.accuratemoneytracker.ui.feature.accounts

import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ui.components.ToastCenter
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.money.MoneyFormatter
import com.androidwalesir.accuratemoneytracker.core.locale.RegionDefaults
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountWithBalance
import com.androidwalesir.accuratemoneytracker.data.prefs.SetupItem
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.ui.navigation.AccountEditRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.androidwalesir.accuratemoneytracker.data.repo.FxRepository
import javax.inject.Inject

data class AccountsUiState(
    val loading: Boolean = true,
    val accounts: List<AccountWithBalance> = emptyList(),
    val baseCurrency: CurrencyCode? = null,
    /** Sum of accounts already in the base currency. */
    val netWorthBase: Money? = null,
    /** Per-currency totals for accounts in other currencies (converted totals come with FX rates later). */
    val otherCurrencyTotals: List<Money> = emptyList(),
    /** Each other-currency total converted at reference rates (null where no rate). Display only. */
    val otherConverted: List<Money?> = emptyList(),
    /** Base total plus all others converted, when every currency has a reference rate. */
    val netWorthConverted: Money? = null,
    val fxDate: java.time.LocalDate? = null,
    val showArchived: Boolean = false,
    val bills: Map<Long, com.androidwalesir.accuratemoneytracker.domain.CardBill> = emptyMap(),
)

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val repo: AccountRepository,
    prefs: UserPrefsRepository,
    fx: FxRepository,
) : ViewModel() {
    private val showArchived = MutableStateFlow(false)

    val state: StateFlow<AccountsUiState> = combine(
        repo.observeWithBalances(includeArchived = true),
        prefs.prefs,
        showArchived,
        fx.latest,
        repo.observeCardBills(),
    ) { list, p, archived, rates, bills ->
        val base = p.baseCurrency
        val active = list.filterNot { it.account.isArchived }
        val byCurrency = active.groupBy { it.account.currency }
            .map { (code, items) -> Money(items.sumOf { it.balanceMinor }, CurrencyCode(code)) }
        val others = byCurrency.filter { it.currency != base }.sortedBy { it.currency.code }
        val baseTotal = base?.let { b -> byCurrency.firstOrNull { it.currency == b } ?: Money.zero(b) }
        val converted = others.map { m -> if (base != null) rates?.convert(m, base) else null }
        AccountsUiState(
            loading = false,
            accounts = list,
            baseCurrency = base,
            netWorthBase = base?.let { b -> byCurrency.firstOrNull { it.currency == b } ?: Money.zero(b) },
            otherCurrencyTotals = byCurrency.filter { it.currency != base }.sortedBy { it.currency.code },
            showArchived = archived,
            bills = bills,
            otherConverted = converted,
            netWorthConverted = if (baseTotal != null && others.isNotEmpty() && converted.all { it != null })
                converted.fold(baseTotal) { acc, m -> acc + m!! } else null,
            fxDate = rates?.date,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountsUiState())

    fun toggleArchived() = showArchived.update { !it }
}

data class AccountEditUiState(
    val loading: Boolean = true,
    val draft: AccountDraft? = null,
    val errors: AccountFormErrors = AccountFormErrors(),
    val suggestedCurrencies: List<CurrencyCode> = emptyList(),
    val linkable: List<AccountEntity> = emptyList(),
    val canDelete: Boolean = false,
    /** What the entries add up to, without the opening balance; null without entries. */
    val entriesMinor: Long? = null,
    val done: Boolean = false,
)

@HiltViewModel
class AccountEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: AccountRepository,
    private val prefs: UserPrefsRepository,
    private val toasts: ToastCenter,
) : ViewModel() {
    private val id = savedState.toRoute<AccountEditRoute>().id
    private val _state = MutableStateFlow(AccountEditUiState())
    val state = _state.asStateFlow()

    fun load(formatter: MoneyFormatter) {
        if (_state.value.draft != null) return
        viewModelScope.launch {
            val p = prefs.prefs.first()
            val base = p.baseCurrency ?: RegionDefaults.currencyFor(p.region)
            val existing = if (id != 0L) repo.get(id) else null
            val draft = existing?.let { AccountDraft.from(it, formatter) }
                ?: AccountDraft(currency = base, type = com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType.BANK, icon = "🏦")
            _state.value = AccountEditUiState(
                loading = false,
                draft = draft,
                suggestedCurrencies = listOf(base, RegionDefaults.currencyFor(p.region)),
                linkable = repo.observeActive().first(),
                canDelete = existing != null && repo.canDelete(id),
                entriesMinor = repo.observeWithBalances(includeArchived = true).first()
                    .firstOrNull { it.account.id == id && it.transactionCount > 0 }?.let { it.balanceMinor - it.account.openingBalanceMinor },
            )
        }
    }

    fun update(d: AccountDraft) = _state.update { it.copy(draft = d) }

    /** Set on the first valid Save, so a double tap can't save twice. */
    private var saving = false

    fun save(decimalSeparator: Char) {
        val d = _state.value.draft ?: return
        when (val v = d.validate(decimalSeparator, fallbackName = "")) {
            is AccountDraft.Validation.Error -> _state.update { it.copy(errors = AccountFormErrors(v.nameError, v.openingError, v.limitError)) }
            is AccountDraft.Validation.Ok -> if (!saving) viewModelScope.launch {
                saving = true
                repo.save(v.entity)
                toasts.saved(R.string.toast_account_saved, v.entity.name)
                if (id == 0L) prefs.markSetupDone(SetupItem.ACCOUNTS)
                _state.update { it.copy(done = true) }
            }
        }
    }

    fun setArchived(archived: Boolean) = viewModelScope.launch {
        repo.setArchived(id, archived)
        toasts.saved(if (archived) R.string.toast_archived else R.string.toast_unarchived, _state.value.draft?.name)
        _state.update { it.copy(done = true) }
    }

    fun delete() = viewModelScope.launch {
        if (repo.delete(id)) {
            toasts.deleted(R.string.toast_account_deleted, _state.value.draft?.name)
            _state.update { it.copy(done = true) }
        }
    }
}
