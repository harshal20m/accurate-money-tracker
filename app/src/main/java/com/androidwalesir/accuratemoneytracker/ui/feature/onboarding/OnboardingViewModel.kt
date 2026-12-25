package com.androidwalesir.accuratemoneytracker.ui.feature.onboarding

import android.content.Context
import com.androidwalesir.accuratemoneytracker.ai.LocalModelStore
import com.androidwalesir.accuratemoneytracker.ai.LocalModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.core.locale.RegionDefaults
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.AccountDraft
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.AccountFormErrors
import com.androidwalesir.accuratemoneytracker.ui.phoneRegion
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
    /** Set on the account step: false = keep the accounts that exist (setup run again). */
    val createAccount: Boolean = true,
    val aiInstalled: Boolean = false,
    val aiModels: List<LocalModel> = emptyList(),
    val aiModel: LocalModel = LocalModel.BETTER,
    val aiProblems: Map<LocalModel, LocalModelStore.Problem> = emptyMap(),
    val ram: Long = 0,
    val freeSpace: Long = 0,
    val mobileData: Boolean = false,
    /** The design the user tapped. Null until then, and the setup waits for it. */
    val look: AppDesign? = null,
) {
    val canContinue: Boolean get() = step != LOOK_STEP || look != null

    companion object { const val STEPS = 5; const val LOOK_STEP = 1; const val CURRENCY_STEP = 2; const val AI_STEP = 4 }
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val prefs: UserPrefsRepository,
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
    private val models: LocalModelStore,
) : ViewModel() {
    private val _state = MutableStateFlow(OnboardingUiState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val p = prefs.prefs.first()
            // Re-run setup starts from the saved choices; first run starts from the phone's region.
            val region = p.region.ifEmpty { context.phoneRegion() ?: "US" }
            val currency = p.baseCurrency ?: RegionDefaults.currencyFor(region)
            _state.value = OnboardingUiState(
                loaded = true,
                region = region,
                currency = currency,
                currencyTouched = p.baseCurrency != null,
                draft = AccountDraft(currency = currency),
                existingAccounts = accounts.count(),
                // Chosen in an earlier setup, or before the phone closed the app during this one.
                look = p.design.takeIf { p.baseCurrency != null || it != AppDesign.NONE },
                aiInstalled = models.isInstalled(p.ai.localModel),
                ram = models.totalRam(),
                freeSpace = models.freeSpace(),
                aiModels = LocalModel.offered(models.totalRam()),
                aiProblems = LocalModel.entries.mapNotNull { m -> models.problem(m)?.let { m to it } }.toMap(),
                // Suggest one that can really be downloaded, if there is any.
                aiModel = listOf(LocalModel.recommended(models.totalRam()), LocalModel.BETTER, LocalModel.LIGHT).let { l -> l.firstOrNull { models.problem(it) == null } ?: l.first() },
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
    fun next() = _state.update { if (it.canContinue) it.copy(step = (it.step + 1).coerceAtMost(OnboardingUiState.STEPS - 1)) else it }

    /** Put on at once, so the choice is made by seeing it. */
    fun setLook(d: AppDesign) {
        _state.update { it.copy(look = d) }
        viewModelScope.launch { prefs.setDesign(d) }
    }

    fun back() = _state.update { it.copy(step = (it.step - 1).coerceAtLeast(0)) }

    /** Account step done: checks the account and goes on to the AI step. Nothing is saved yet. */
    fun accountChosen(createAccount: Boolean, decimalSeparator: Char, fallbackName: String) {
        val v = _state.value.draft.validate(decimalSeparator, fallbackName)
        if (createAccount && v is AccountDraft.Validation.Error) {
            _state.update { it.copy(errors = AccountFormErrors(v.nameError, v.openingError, v.limitError), editingAccount = true) }
            return
        }
        _state.update { it.copy(createAccount = createAccount, step = OnboardingUiState.AI_STEP) }
    }

    fun chooseModel(m: LocalModel) = _state.update { it.copy(aiModel = m) }
    fun setMobileData(on: Boolean) = _state.update { it.copy(mobileData = on) }

    /** A copy saved earlier was taken back. */
    fun aiRestored() = _state.update { it.copy(aiInstalled = true) }

    /** Starts the model's download, which goes on in the background, and finishes setup. */
    fun downloadAi(decimalSeparator: Char, fallbackName: String) {
        if (_state.value.saving) return
        models.download(_state.value.aiModel, anyNetwork = _state.value.mobileData)
        finish(decimalSeparator, fallbackName)
    }

    /** Saves everything. [fallbackName] is the localized default account name ("Cash"). */
    fun finish(decimalSeparator: Char, fallbackName: String) {
        val s = _state.value
        if (s.saving) return
        val entity = if (s.createAccount) {
            when (val v = s.draft.validate(decimalSeparator, fallbackName)) {
                is AccountDraft.Validation.Error -> {
                    _state.update { it.copy(errors = AccountFormErrors(v.nameError, v.openingError, v.limitError), editingAccount = true, step = OnboardingUiState.AI_STEP - 1) }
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
