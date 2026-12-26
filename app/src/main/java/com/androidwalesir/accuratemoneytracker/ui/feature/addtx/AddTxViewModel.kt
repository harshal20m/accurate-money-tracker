package com.androidwalesir.accuratemoneytracker.ui.feature.addtx

import com.androidwalesir.accuratemoneytracker.data.repo.LoanLink
import com.androidwalesir.accuratemoneytracker.domain.SplitMath
import com.androidwalesir.accuratemoneytracker.domain.Split
import androidx.lifecycle.SavedStateHandle
import com.androidwalesir.accuratemoneytracker.data.db.entity.DetectionStatus
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ui.components.ToastKind
import com.androidwalesir.accuratemoneytracker.ui.components.ToastCenter
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.core.locale.RegionDefaults
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionSource
import com.androidwalesir.accuratemoneytracker.detection.DetectionRepository
import com.androidwalesir.accuratemoneytracker.core.money.AmountParser
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.KeypadExpression
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.repo.LendRepository
import com.androidwalesir.accuratemoneytracker.data.repo.ProjectRepository
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.domain.BuildResult
import com.androidwalesir.accuratemoneytracker.ui.feature.lending.AskFor
import com.androidwalesir.accuratemoneytracker.domain.Favourite
import com.androidwalesir.accuratemoneytracker.domain.QuickEntryParser
import com.androidwalesir.accuratemoneytracker.domain.TransactionBuilder
import com.androidwalesir.accuratemoneytracker.domain.TransactionInput
import com.androidwalesir.accuratemoneytracker.ui.inAppLanguage
import com.androidwalesir.accuratemoneytracker.ui.moneyFormatter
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
    /** Null for a plain Add button: the type of the last entry made there. */
    val type: TransactionType? = null,
    val accountId: Long? = null,
    /** Copy this transaction into a new one dated today. */
    val duplicateOf: Long = 0,
    /** Prefill from a recurring rule (a bill reminder tap). */
    val ruleId: Long = 0,
    /** Add straight into this project (from the project screen). */
    val projectId: Long = 0,
    /** Review a transaction found in a bank SMS or notification. */
    val detectionId: Long = 0,
    /** A new expense in this category (the quick add widget). */
    val categoryId: Long? = null,
) {
    /** The type a new entry starts with. A transfer needs two accounts, so with one it starts as an expense. */
    fun startType(last: TransactionType?, accounts: Int): TransactionType =
        type ?: last?.takeIf { it != TransactionType.TRANSFER || accounts > 1 } ?: TransactionType.EXPENSE
}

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
    val projectId: Long? = null,
    /** The entry being edited, so links the sheet doesn't show (rule, loan, source) survive an edit. */
    val original: TransactionEntity? = null,
    /** Set when reviewing a detection: saving marks it added and records where it came from. */
    val detectionId: Long? = null,
    /** The recurring rule this pays, when opened from its reminder. */
    val ruleId: Long? = null,
    val detectionSource: TransactionSource? = null,
    /** The AI engine is filling what the quick-entry rules missed. */
    val aiWorking: Boolean = false,
    /** Some fields came from the AI engine: the sheet says so until the user saves. */
    val aiFilled: Boolean = false,
    /** Opened with the Add button (not an edit, copy, bill or detection): kept as a draft when not saved. */
    val plainNew: Boolean = false,
    /** Brought back from a draft. */
    val restored: Boolean = false,
    /** The day the sheet was opened for. */
    val openedFor: LocalDate = LocalDate.now(),
    /** The category is last time's choice, not picked now: a known merchant may still change it. */
    val categoryPreset: Boolean = false,
    /** A new expense shared with friends; the amount is the whole bill. */
    val split: Split? = null,
    /** The category's name: what the friends' shares are called when there is no note. */
    val splitLabel: String? = null,
    val splitError: Boolean = false,
    /** Editing: the entry is the user's share of a bill split with them. */
    val splitWith: List<String> = emptyList(),
    /** Editing: the entry belongs to a loan, so its type and its currency stay what they are. */
    val loan: LoanLink? = null,
    /** Filled in from this favourite, which needs something more (mostly the amount). */
    val favourite: Favourite? = null,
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
    /** All projects (the picker offers active ones). */
    val projects: List<ProjectEntity> = emptyList(),
    /** Show "Swipe for more" under the categories until the user has done it once. */
    val showSwipeHint: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AddTxViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val saved: SavedStateHandle,
    private val txRepo: TransactionRepository,
    private val accountRepo: AccountRepository,
    private val categoryRepo: CategoryRepository,
    private val prefs: UserPrefsRepository,
    private val recurring: RecurringRepository,
    private val scheduler: WorkScheduler,
    private val projects: ProjectRepository,
    private val lending: LendRepository,
    private val detections: DetectionRepository,
    private val ai: com.androidwalesir.accuratemoneytracker.ai.AiEngine,
    fx: FxRepository,
    private val clock: Clock,
    private val toasts: ToastCenter,
) : ViewModel() {
    private var suggestJob: Job? = null
    private var quickJob: Job? = null

    private val _form = MutableStateFlow(AddTxForm())
    val form = _form.asStateFlow()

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
        projects.observeAll(),
    ) { accounts, cats, p, rates, ps ->
        AddTxRefs(accounts, cats, p.baseCurrency, RegionDefaults.paymentModesFor(p.region), rates, ps, showSwipeHint = !p.categorySwipeSeen)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AddTxRefs())

    val favourites: StateFlow<List<Favourite>> = prefs.prefs.map { it.favourites }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** People the user already has loans with, for splitting. */
    val people: StateFlow<List<String>> = lending.observePeople().map { l -> l.map { it.name } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var lastRequest = AddRequest()

    init {
        // Every change of an unsaved new entry is kept, so nothing depends on how the sheet goes away.
        viewModelScope.launch {
            _form.collect { f ->
                if (!f.visible || !f.ready || !f.plainNew) return@collect
                val draft = AddDraft.of(f)
                if (draft != null) saved[DRAFT] = draft.toJson() else saved.remove<String>(DRAFT)
            }
        }
    }

    fun swipeSeen() = viewModelScope.launch { prefs.setCategorySwipeSeen() }

    /** Drops the restored draft and begins an empty entry. */
    fun startOver() {
        saved.remove<String>(DRAFT)
        open(lastRequest)
    }

    /** Last time's category for [t], if it can still be used. */
    private suspend fun lastCategory(t: TransactionType): Long? {
        val p = prefs.prefs.first()
        val id = when (t) {
            TransactionType.EXPENSE -> p.lastExpenseCategoryId
            TransactionType.INCOME -> p.lastIncomeCategoryId
            TransactionType.TRANSFER -> null
        } ?: return null
        val want = if (t == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
        return categoryRepo.get(id)?.takeIf { !it.isArchived && it.type == want }?.id
    }

    fun open(req: AddRequest) {
        lastRequest = req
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
            val day = req.date ?: LocalDate.now(clock)
            // During an active project (a trip, say), new entries are tagged with it; the chip can be removed.
            val autoProject = req.projectId.takeIf { it != 0L } ?: projects.activeOn(day)?.id
            val detected = if (req.detectionId != 0L) detections.get(req.detectionId) else null
            // Already added (from the inbox or the notification): show that entry instead of offering a second one.
            detected?.transactionId?.let { txRepo.get(it) }?.takeIf { !it.isDeleted && detected.status == DetectionStatus.ACCEPTED }?.let {
                open(AddRequest(txId = it.id))
                return@launch
            }
            _form.value = if (detected != null) {
                val d = detected
                val at = Instant.ofEpochMilli(d.receivedAt).atZone(runCatching { ZoneId.of(d.zoneId) }.getOrDefault(ZoneId.systemDefault()))
                AddTxForm(
                    visible = true, ready = true,
                    type = d.type,
                    expr = plain(Money(d.amountMinor, CurrencyCode(d.currency))),
                    accountId = d.accountId?.takeIf { id -> accounts.any { it.id == id } } ?: defaultAccount,
                    toAccountId = d.toAccountId,
                    categoryId = d.categoryId,
                    date = DayKey.toDate(d.localDate),
                    time = at.toLocalTime(),
                    merchant = d.merchant.orEmpty(),
                    paymentMode = d.paymentMode,
                    showMore = d.merchant != null,
                    projectId = d.projectId,
                    detectionId = d.id,
                    detectionSource = d.source,
                )
            } else if (rule != null) {
                AddTxForm(
                    visible = true, ready = true,
                    type = rule.type,
                    expr = plain(Money(rule.amountMinor, CurrencyCode(rule.currency))),
                    accountId = rule.accountId.takeIf { id -> accounts.any { it.id == id } } ?: defaultAccount,
                    categoryId = rule.categoryId,
                    date = req.date ?: LocalDate.now(clock),
                    note = rule.note.orEmpty(),
                    merchant = rule.merchant.orEmpty(),
                    projectId = autoProject,
                    ruleId = rule.id,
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
                    toAmountText = if (src.toAmountMinor != null && toCurrency != null) context.moneyFormatter(prefs.prefs.first().region).forEditing(Money(src.toAmountMinor, toCurrency)) else "",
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
                    projectId = if (editing) src.projectId else src.projectId ?: autoProject,
                    original = if (editing) src else null,
                    splitWith = if (editing) lending.splitWith(src.id) else emptyList(),
                    loan = if (editing) lending.linkOf(src) else null,
                )
            } else {
                val draft = saved.get<String>(DRAFT)?.let(AddDraft::fromJson)
                    ?.let { d -> if (accounts.any { it.id == d.accountId }) d else d.copy(accountId = defaultAccount) }
                val type = req.startType(p.lastType, accounts.size)
                val wanted = req.categoryId?.takeIf { id -> categoryRepo.observeAll().first().any { it.id == id } }
                // An entry that was begun goes on, but only as what the tapped category is for.
                val form = draft?.toForm(req, day)?.takeIf { wanted == null || it.type == type } ?: AddTxForm(
                    visible = true, ready = true, type = type, accountId = defaultAccount,
                    date = day, projectId = autoProject, plainNew = true, openedFor = day,
                    categoryId = lastCategory(type), categoryPreset = true,
                    paymentMode = p.lastPaymentMode?.takeIf { it in RegionDefaults.paymentModesFor(p.region) },
                )
                if (wanted == null) form else form.copy(categoryId = wanted, categoryPreset = false)
            }
        }
    }

    /** For the keypad, whose decimal sign is always a point. */
    private fun plain(m: Money) = m.toMajor().stripTrailingZeros().toPlainString()

    fun close() {
        val kept = _form.value.visible && AddDraft.of(_form.value) != null
        _form.update { it.copy(visible = false) }
        if (kept) toasts.show(ToastKind.WARNING, R.string.toast_draft_kept)
    }
    fun update(f: (AddTxForm) -> AddTxForm) = _form.update { f(it).copy(error = null, splitError = false) }

    fun setType(t: TransactionType) {
        if (t == _form.value.type || _form.value.loan != null) return
        update {
            it.copy(type = t, split = if (t == TransactionType.EXPENSE) it.split else null, categoryId = null, categoryPreset = false, toAccountId = if (t == TransactionType.TRANSFER) it.toAccountId else null)
        }
        if (_form.value.plainNew) viewModelScope.launch {
            val id = lastCategory(t) ?: return@launch
            _form.update { if (it.type == t && it.categoryId == null) it.copy(categoryId = id, categoryPreset = true) else it }
        }
    }

    fun setSplit(s: Split?) = update { it.copy(split = s, splitError = false) }

    fun setCategory(id: Long) = update { it.copy(categoryId = id, categoryPreset = false) }

    /** Merchant typed: if no category is chosen yet, pick the one learned for this merchant. */
    fun setMerchant(v: String) {
        update { it.copy(merchant = v) }
        suggestJob?.cancel()
        if (_form.value.categoryId != null && !_form.value.categoryPreset || v.isBlank() || _form.value.type == TransactionType.TRANSFER) return
        suggestJob = viewModelScope.launch {
            delay(300)
            val id = txRepo.suggestCategory(v) ?: return@launch
            if (refs.value.categories.none { it.id == id }) return@launch // other type or archived
            _form.update { if ((it.categoryId == null || it.categoryPreset) && it.merchant == v) it.copy(categoryId = id) else it }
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
                aiFilled = false,
            )
        }
        // Rules first; the AI engine only fills what they missed (amount or category), and only if it's set up.
        if (r.amount != null && r.categoryId != null) return
        quickJob?.cancel()
        quickJob = viewModelScope.launch {
            if (!ai.isAvailable()) return@launch
            val catName = { c: CategoryEntity -> names[c.id] ?: c.name }
            val cats = refs.value.categories
            val accounts = refs.value.accounts
            update { it.copy(aiWorking = true) }
            val g = ai.run(
                com.androidwalesir.accuratemoneytracker.ai.AiTasks.quickEntry(
                    text, LocalDate.now(clock), cats.map(catName).distinct(), accounts.map { it.name }.distinct(),
                ),
            )?.value
            update { f ->
                if (g == null) return@update f.copy(aiWorking = false)
                val acc = if (r.accountId == null) g.account?.let { n -> accounts.firstOrNull { it.name == n }?.id } else null
                val accountId = acc ?: f.accountId
                val minor = currencyOf(accountId)?.minorUnits ?: 2
                f.copy(
                    aiWorking = false,
                    aiFilled = true,
                    expr = if (r.amount == null && g.amount != null) g.amount.setScale(minor, RoundingMode.HALF_EVEN).stripTrailingZeros().toPlainString() else f.expr,
                    categoryId = if (r.categoryId == null) g.category?.let { n -> cats.firstOrNull { catName(it) == n }?.id } ?: f.categoryId else f.categoryId,
                    accountId = accountId,
                    date = if (r.date == null) g.date ?: f.date else f.date,
                )
            }
        }
    }

    fun save(decimalSeparator: Char) {
        val f = _form.value
        // Saving hides the sheet; a second tap while it slides away must not save again.
        if (!f.visible) return
        val currency = currencyOf(f.accountId)
        if (currency == null) { _form.update { it.copy(error = BuildResult.Error.ACCOUNT_REQUIRED) }; return }
        val base = refs.value.baseCurrency ?: currency
        val amount = KeypadExpression.evaluate(f.expr, currency) ?: Money.zero(currency)
        val toCurrency = currencyOf(f.toAccountId)
        val toAmount = if (f.type == TransactionType.TRANSFER && toCurrency != null && toCurrency != currency)
            (AmountParser.parse(f.toAmountText, toCurrency, decimalSeparator) as? AmountParser.Result.Ok)?.money ?: Money.zero(toCurrency)
        else null
        // Only the user's own share is spending.
        val split = f.split?.takeIf { f.id == 0L && f.type == TransactionType.EXPENSE }
        val mine = if (split == null) amount else SplitMath.shares(amount.minor, split)?.let { Money(it.mine, currency) }
        if (mine == null) { _form.update { it.copy(splitError = true) }; return }
        val input = TransactionInput(
            id = f.id,
            type = f.type,
            amount = mine,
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
            projectId = f.projectId,
            lendBorrowId = f.original?.lendBorrowId,
        )
        val zone = ZoneId.systemDefault()
        when (val r = TransactionBuilder.build(input, base, zone, ZonedDateTime.now(clock.withZone(zone)))) {
            is BuildResult.Error -> _form.update { it.copy(error = r) }
            is BuildResult.Ok -> {
                _form.update { it.copy(visible = false) }
                if (f.plainNew) saved.remove<String>(DRAFT)
                val o = f.original
                val entity = if (o == null) r.entity.copy(source = f.detectionSource ?: r.entity.source, recurringRuleId = f.ruleId) else r.entity.copy(
                    source = o.source, recurringRuleId = o.recurringRuleId, importBatchId = o.importBatchId, attachmentUri = o.attachmentUri,
                )
                viewModelScope.launch {
                    val tags = f.tagsText.split(',')
                    val savedId = if (split == null) txRepo.save(entity, tags)
                    else lending.saveSplit(entity, tags, amount, split, entity.note ?: entity.merchant ?: f.splitLabel)
                    f.detectionId?.let { detections.markAccepted(it, savedId) }
                    // A favourite brings its own choices; the next entry starts like the one before it.
                    if (f.favourite == null) prefs.setLastUsedAccount(f.accountId)
                    val usual = f.plainNew && f.favourite == null
                    if (usual) prefs.setLastType(f.type)
                    if (usual && f.type != TransactionType.TRANSFER) prefs.setLastChoices(f.type == TransactionType.INCOME, f.categoryId, f.paymentMode)
                    o?.let { lending.corrected(it, entity) }
                    scheduler.checkBudgetsSoon()
                    announce(entity.copy(id = savedId), isNew = o == null, f.detectionId, split?.people?.joinToString(", ") { it.name }?.let { "👥 $it" }, asks(split, amount, entity, f.splitLabel))
                }
            }
        }
    }

    /**
     * One tap: saves [fav] on the sheet's day, or fills it in when something is missing (its amount changes, or its
     * account or category is gone). The choices kept for the next entry stay as they are.
     */
    fun useFavourite(fav: Favourite) {
        val f = _form.value
        if (!f.visible || !f.ready || f.id != 0L) return
        val currency = currencyOf(fav.accountId)
        val fits = currency?.code == fav.currency
        val category = fav.categoryId.takeIf { id -> refs.value.categories.any { it.id == id } }
        val amount = fav.amountMinor?.takeIf { fits }?.let { Money(it, CurrencyCode(fav.currency)) }
        val filled = f.copy(
            type = fav.type, accountId = if (currency != null) fav.accountId else f.accountId, categoryId = category, categoryPreset = false,
            paymentMode = fav.paymentMode, note = fav.note.orEmpty(), merchant = fav.merchant.orEmpty(), expr = amount?.let(::plain).orEmpty(), favourite = fav, error = null,
        )
        if (amount == null || category == null) { _form.value = filled; return }
        val input = TransactionInput(
            type = fav.type, amount = amount, accountId = fav.accountId, categoryId = category, note = filled.note, merchant = filled.merchant,
            paymentMode = fav.paymentMode, date = f.date, projectId = f.projectId,
        )
        val zone = ZoneId.systemDefault()
        val built = TransactionBuilder.build(input, refs.value.baseCurrency ?: amount.currency, zone, ZonedDateTime.now(clock.withZone(zone))) as? BuildResult.Ok
        if (built == null) { _form.value = filled; return }
        _form.update { it.copy(visible = false) }
        val account = refs.value.accounts.firstOrNull { it.id == fav.accountId }?.name
        viewModelScope.launch {
            val id = txRepo.save(built.entity)
            scheduler.checkBudgetsSoon()
            // The second tea of a day is no mistake, so there's no warning about the same amount.
            toasts.show(
                ToastKind.SAVED, if (fav.type == TransactionType.INCOME) R.string.toast_added_income else R.string.toast_added_expense, amount, fav.type, categoryRepo.get(category),
                listOfNotNull(fav.name.ifBlank { null }, account).joinToString(" · "), onUndo = { txRepo.delete(id); scheduler.checkBudgetsSoon() },
            )
        }
    }

    /** "Expense added" with Undo, or a warning when the same amount is already there for that day. */
    /** Friends who now owe the user their share: they can be asked at once. */
    val askFriends = kotlinx.coroutines.flow.MutableSharedFlow<List<AskFor>>(extraBufferCapacity = 1)

    private fun asks(split: Split?, total: Money, tx: TransactionEntity, label: String?): List<AskFor> =
        if (split == null || split.paidBy != null) emptyList()
        else com.androidwalesir.accuratemoneytracker.domain.SplitMath.debts(total.minor, split).orEmpty().map { (name, minor) -> AskFor(name, minor, total.currency.code, tx.note ?: tx.merchant ?: label, tx.localDate) }

    private suspend fun announce(tx: TransactionEntity, isNew: Boolean, detectionId: Long?, detail: String? = null, asks: List<AskFor> = emptyList()) {
        val next = asks.takeIf { it.isNotEmpty() }?.let { l -> R.string.ask_now to { askFriends.tryEmit(l); Unit } }
        val money = Money(tx.amountMinor, CurrencyCode(tx.currency))
        val category = tx.categoryId?.let { categoryRepo.get(it) }
        val undo: suspend () -> Unit = {
            txRepo.delete(tx.id)
            detectionId?.let { detections.reopen(it) }
            scheduler.checkBudgetsSoon()
        }
        if (!isNew) {
            toasts.show(ToastKind.SAVED, R.string.toast_updated, money, tx.type, category)
        } else if (txRepo.sameDayTwin(tx) != null) {
            toasts.show(ToastKind.WARNING, R.string.toast_added_twin, money, tx.type, category, onUndo = undo, next = next)
        } else {
            val message = when (tx.type) {
                TransactionType.EXPENSE -> R.string.toast_added_expense
                TransactionType.INCOME -> R.string.toast_added_income
                TransactionType.TRANSFER -> R.string.toast_added_transfer
            }
            toasts.show(ToastKind.SAVED, message, money, tx.type, category, detail, undo, next)
        }
    }

    fun delete() {
        val id = _form.value.id
        if (id == 0L) return
        _form.update { it.copy(visible = false) }
        deleteById(id)
    }

    /** Soft-deletes and offers Undo. */
    fun deleteById(id: Long) {
        viewModelScope.launch {
            val opensLoan = txRepo.get(id)?.let { lending.linkOf(it) }?.opens == true
            txRepo.delete(id)
            val tx = txRepo.get(id) ?: return@launch
            tx.lendBorrowId?.let { lending.syncStatus(it) }
            scheduler.checkBudgetsSoon()
            toasts.show(
                ToastKind.DELETED, R.string.tx_deleted, Money(tx.amountMinor, CurrencyCode(tx.currency)), tx.type,
                tx.categoryId?.let { categoryRepo.get(it) },
                detail = if (opensLoan) context.inAppLanguage().getString(R.string.loan_stays) else null, onUndo = { restore(id) },
            )
        }
    }

    private suspend fun restore(id: Long) {
        txRepo.restore(id)
        txRepo.get(id)?.lendBorrowId?.let { lending.syncStatus(it) }
        scheduler.checkBudgetsSoon()
    }

    private companion object {
        const val DRAFT = "add_draft"
        val OPS = setOf(KeypadExpression.PLUS, KeypadExpression.MINUS, KeypadExpression.TIMES)
    }
}
