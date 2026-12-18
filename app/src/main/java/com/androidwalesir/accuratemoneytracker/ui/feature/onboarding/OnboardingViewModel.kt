package com.androidwalesir.accuratemoneytracker.ui.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.core.locale.RegionDefaults
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.AccountDraft
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.AccountFormErrors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

data class OnboardingUiState(
    val loaded: Boolean = false,
    val step: Int = 0,
    val region: String = "US",
    val currency: CurrencyCode = CurrencyCode("USD"),
    /** Once the user picks a currency we stop following the region's default. */
    val currencyTouched: Boolean = false,
    val draft: AccountDraft = AccountDraft(currency = CurrencyCode("USD")),
    val accountTouched: Boolean = false,
    val editingAccount: Boolean = false,
    val existingAccounts: Int = 0,
    val errors: AccountFormErrors = AccountFormErrors(),
    val saving: Boolean = false,
) {
    companion object { const val STEPS = 3 }
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val prefs: UserPrefsRepository,
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(OnboardingUiState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val p = prefs.prefs.first()
            // Re-run setup starts from the saved choices; first run starts from the device locale.
            val region = p.region.ifEmpty { Locale.getDefault().country.takeIf { it.length == 2 } ?: "US" }
            val currency = p.baseCurrency ?: RegionDefaults.currencyFor(region)
            _state.value = OnboardingUiState(
                loaded = true,
                region = region,
                currency = currency,
                currencyTouched = p.baseCurrency != null,
                draft = AccountDraft(currency = currency),
                existingAccounts = accounts.count(),
            )
        }
    }

    fun setRegion(region: String) = _state.update { s ->
        val c = if (s.currencyTouched) s.currency else RegionDefaults.currencyFor(region)
        s.copy(region = region, currency = c, draft = if (s.accountTouched) s.draft else s.draft.copy(currency = c))
    }

    fun setCurrency(c: CurrencyCode) = _state.update { s ->
        s.copy(currency = c, currencyTouched = true, draft = if (s.accountTouched) s.draft else s.draft.copy(currency = c))
    }

    fun updateDraft(d: AccountDraft) = _state.update { it.copy(draft = d, accountTouched = true, errors = AccountFormErrors()) }
    fun editAccount() = _state.update { it.copy(editingAccount = true) }
    fun next() = _state.update { it.copy(step = (it.step + 1).coerceAtMost(OnboardingUiState.STEPS - 1)) }
    fun back() = _state.update { it.copy(step = (it.step - 1).coerceAtLeast(0)) }

    /**
     * Finishes setup. [createAccount] = false keeps existing accounts (re-run setup).
     * [fallbackName] is the localized default account name ("Cash").
     */
    fun finish(createAccount: Boolean, decimalSeparator: Char, fallbackName: String) {
        val s = _state.value
        if (s.saving) return
        val entity = if (createAccount) {
            when (val v = s.draft.validate(decimalSeparator, fallbackName)) {
                is AccountDraft.Validation.Error -> {
                    _state.update { it.copy(errors = AccountFormErrors(v.nameError, v.openingError, v.limitError), editingAccount = true) }
                    return
                }
                is AccountDraft.Validation.Ok -> v.entity
            }
        } else null
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            categories.seedDefaultsIfEmpty(s.region)
            if (entity != null) prefs.setLastUsedAccount(accounts.save(entity))
            prefs.completeOnboarding(s.region, s.currency)
        }
    }
}
