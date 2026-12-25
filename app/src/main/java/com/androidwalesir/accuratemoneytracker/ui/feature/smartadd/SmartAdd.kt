package com.androidwalesir.accuratemoneytracker.ui.feature.smartadd

import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import com.androidwalesir.accuratemoneytracker.domain.PayeeReader
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands
import com.androidwalesir.accuratemoneytracker.ui.components.LocalToday
import com.androidwalesir.accuratemoneytracker.ui.components.splitText
import com.androidwalesir.accuratemoneytracker.ui.components.splitLabel
import com.androidwalesir.accuratemoneytracker.ui.components.SplitSheet
import com.androidwalesir.accuratemoneytracker.data.repo.LendRepository
import com.androidwalesir.accuratemoneytracker.domain.SplitReader
import com.androidwalesir.accuratemoneytracker.domain.SplitMath
import com.androidwalesir.accuratemoneytracker.domain.Split
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.layout.Box
import com.androidwalesir.accuratemoneytracker.ui.feature.ai.title
import com.androidwalesir.accuratemoneytracker.ai.LocalModel
import com.androidwalesir.accuratemoneytracker.ui.feature.ai.UnlockAiCard
import com.androidwalesir.accuratemoneytracker.ai.EntryThinker
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.domain.MoneyMath
import com.androidwalesir.accuratemoneytracker.ai.ToolRequest
import com.androidwalesir.accuratemoneytracker.ai.Tool
import com.androidwalesir.accuratemoneytracker.ai.RequestReader
import com.androidwalesir.accuratemoneytracker.ai.AiRequest
import com.androidwalesir.accuratemoneytracker.domain.MoneyQuestions
import com.androidwalesir.accuratemoneytracker.ai.AiProvider
import com.androidwalesir.accuratemoneytracker.ui.feature.ai.AiDownloadCard
import com.androidwalesir.accuratemoneytracker.ai.SmallChat
import com.androidwalesir.accuratemoneytracker.ai.LiteRtProvider
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.androidwalesir.accuratemoneytracker.ui.components.ToastKind
import com.androidwalesir.accuratemoneytracker.ui.components.ToastCenter
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.domain.ChatCommands
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.androidwalesir.accuratemoneytracker.core.time.Periods
import com.androidwalesir.accuratemoneytracker.core.locale.RegionDefaults
import com.androidwalesir.accuratemoneytracker.domain.SmallTalk
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.CompletableDeferred
import com.androidwalesir.accuratemoneytracker.detection.ParseResult
import com.androidwalesir.accuratemoneytracker.detection.MessageParser
import com.androidwalesir.accuratemoneytracker.detection.MerchantNames
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ai.AiEngine
import com.androidwalesir.accuratemoneytracker.ai.AiProviderId
import com.androidwalesir.accuratemoneytracker.ai.AiTasks
import com.androidwalesir.accuratemoneytracker.core.money.AmountParser
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.DetectedTransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionSource
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.detection.DetectionRepository
import com.androidwalesir.accuratemoneytracker.domain.BuildResult
import com.androidwalesir.accuratemoneytracker.domain.CategoryKeywords
import com.androidwalesir.accuratemoneytracker.domain.DayEntryParser
import com.androidwalesir.accuratemoneytracker.domain.QuickEntryParser
import com.androidwalesir.accuratemoneytracker.domain.TransactionBuilder
import com.androidwalesir.accuratemoneytracker.domain.TransactionInput
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.AppCard
import com.androidwalesir.accuratemoneytracker.ui.components.DatePickDialog
import com.androidwalesir.accuratemoneytracker.ui.components.GroupCard
import com.androidwalesir.accuratemoneytracker.ui.components.HeroCard
import com.androidwalesir.accuratemoneytracker.ui.components.LabeledDivider
import com.androidwalesir.accuratemoneytracker.ui.components.SearchablePickerDialog
import com.androidwalesir.accuratemoneytracker.ui.components.StatusPill
import com.androidwalesir.accuratemoneytracker.ui.components.Tone
import com.androidwalesir.accuratemoneytracker.ui.components.mediumDate
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import com.androidwalesir.accuratemoneytracker.ui.navigation.SmartAddRoute
import com.androidwalesir.accuratemoneytracker.ui.theme.expenseColor
import com.androidwalesir.accuratemoneytracker.ui.theme.incomeColor
import com.androidwalesir.accuratemoneytracker.work.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject

/** One entry waiting for the user's check. "Assumed" fields were not in the text and are shown as questions. */
data class EntryDraft(
    val key: Long,
    val type: TransactionType,
    val amountText: String,
    val date: LocalDate,
    val dateAssumed: Boolean,
    val categoryId: Long?,
    val accountId: Long?,
    val accountAssumed: Boolean,
    val note: String?,
    /** The words it came from. */
    val source: String,
    /** The shop or person, when the words name one; the user can fill it in. */
    val merchant: String? = null,
    /** The model on the phone thought about what it is; the user checks it. */
    val categoryAssumed: Boolean = false,
    /** Shared with friends: the amount is the whole bill. Without people the user is asked who. */
    val split: Split? = null,
)

/** A bank message shown above the entry it was read from. */
data class SourceMessage(val sender: String?, val text: String)

data class SmartRefs(
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val base: CurrencyCode? = null,
    val lastAccountId: Long? = null,
    val reminderOn: Boolean = false,
)

/** What the app says back when the text wasn't an entry. Numbers always come from the user's own data. */
sealed interface Reply {
    data class Said(val kind: SmallTalk.Kind, val variant: Int) : Reply
    data class FromAi(val text: String) : Reply
    /** "had lunch with friends": all that's missing is the amount. */
    data object AskAmount : Reply
    /** Entries the user asked to see; [money] is their sum when they are all of one kind. */
    data class Entries(val rows: List<TransactionRow>, val count: Int, val money: Money?, val period: SmallTalk.Period?, val word: String?) : Reply
    /** Something to set up that still misses [need]; the next message may answer it. */
    data class Ask(val make: MakeCommands.Make, val need: MakeCommands.Need) : Reply
    /** Waiting for a yes or no. */
    data class Confirm(val change: PendingChange) : Reply
    data class Done(val change: PendingChange) : Reply
    data class Note(val kind: NoteKind) : Reply
    data class Total(
        val period: SmallTalk.Period, val income: Boolean, val money: Money, val count: Int, val unconverted: Int,
        val category: CategoryEntity?, val top: CategoryEntity?, val topMoney: Money?,
        /** What was asked about when it is no category: a shop or a word from the notes. */
        val word: String? = null,
    ) : Reply
    /** Looked up in the database. [words]: the AI's comment or tip below them. */
    data class Facts(
        val facts: List<Fact>, val words: String? = null,
        /** The answer in the words of the model on this phone, checked against the facts. */
        val lead: String? = null,
    ) : Reply
    /** Nothing is called [word], or there's nothing on it in [period]; [ideas] can be asked about instead. */
    data class Missing(val word: String, val known: Boolean, val period: SmallTalk.Period?, val ideas: List<About>) : Reply
    data object Help : Reply
    /** An answer from an opened chat, as it was shown then. */
    data class Past(val text: String) : Reply
    /** The entries the user saved from this message. */
    data class Saved(val items: List<Item>) : Reply { data class Item(val note: String?, val categoryId: Long?, val money: Money, val with: String? = null) }
    data class Balances(val totals: List<Money>, val accounts: Int) : Reply
}

/** Short fixed answers about commands. */
enum class NoteKind { NOT_FOUND, KEPT, UNDONE, NOTHING_TO_UNDO, NOT_HERE, NO_CATEGORY, TRANSFER, FAILED, NO_ANSWER, NEEDS_AI, TOO_MANY, CHANGE_WHAT, ONE_LOAN, NO_LOAN, TOO_MUCH, NO_ACCOUNT, EXISTS, OPEN_LOAN, NO_HABIT, NO_BUDGET, NO_GOAL }

/** A little push towards today's entries, at most once per visit. */
sealed interface Nudge {
    data class Streak(val days: Int) : Nudge
    data class KeepStreak(val days: Int) : Nudge
    data object StartToday : Nudge
}

data class ChatTurn(
    val id: Long, val said: String, val reply: Reply, val nudge: Nudge?,
    /** The question behind a total, so "and last week?" can build on it. */
    val question: SmallTalk.Talk.HowMuch? = null,
    /** The same for a question answered with facts. */
    val asked: MoneyQuestions.Question? = null,
    /** What the message asked the app to do, for "show those" and "and last month?". */
    val request: ToolRequest? = null,
)

data class SmartUi(
    val text: String = "",
    val working: Boolean = false,
    /** What the model is thinking about right now. */
    val thinkingOf: String? = null,
    /** Who read the text: null = the built-in rules. */
    val readBy: AiProviderId? = null,
    val understood: Boolean = false,
    val aiAvailable: Boolean = false,
    val drafts: List<EntryDraft> = emptyList(),
    val savedIds: List<Long> = emptyList(),
    val detection: DetectedTransactionEntity? = null,
    /** Drafts (by key) for which the same amount is already recorded that day. */
    val twins: Set<Long> = emptySet(),
    /** Fixing: the messages about this payment; empty when they came in before texts were kept. */
    val messages: List<SourceMessage> = emptyList(),
    val readingMessage: Boolean = false,
    /** Who filled the gaps in the message reading: null = the rules alone. */
    val messageReadBy: AiProviderId? = null,
    /** Small talk and answers, newest last; [ChatHistory] keeps their text. */
    val chat: List<ChatTurn> = emptyList(),
    /** When the opened chat from the history was last used. */
    val openedFrom: Long? = null,
    /** Who answers: a model on the phone, or with [online] the user's own key; neither = the rules. */
    val model: LocalModel? = null,
    val online: Boolean = false,
    /** Days in a row with entries, counted after saving. */
    val streak: Int = 0,
)

/**
 * "Tell AI": the user describes one or many entries in words; the rules (then the AI engine, if set up) turn them
 * into drafts; anything missing is asked on each draft; nothing is written until the user confirms the summary.
 * With a detection id it first reads the bank message again and fills the entry from it, then the user can
 * say in words what is still wrong.
 */
@HiltViewModel
class SmartAddViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val txRepo: TransactionRepository,
    private val accountRepo: AccountRepository,
    categoryRepo: CategoryRepository,
    private val prefs: UserPrefsRepository,
    private val detections: DetectionRepository,
    private val ai: AiEngine,
    private val scheduler: WorkScheduler,
    private val clock: Clock,
    private val commands: ChatCommandRunner,
    private val toasts: ToastCenter,
    private val history: ChatHistory,
    private val local: LiteRtProvider,
    private val money: MoneyFacts,
    private val tools: MoneyTools,
    private val lending: LendRepository,
    private val maker: MakeRunner,
) : ViewModel() {
    /** People the user already has loans with, for splitting. */
    val people: StateFlow<List<String>> = lending.observePeople().map { l -> l.map { it.name } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val detectionId = savedState.toRoute<SmartAddRoute>().detectionId
    private var nextKey = (history.turns.maxOfOrNull { it.id } ?: 0L) + 1
    private var job: Job? = null

    val refs: StateFlow<SmartRefs> = combine(accountRepo.observeActive(), categoryRepo.observeAll(), prefs.prefs) { a, c, p ->
        SmartRefs(a, c.filterNot { it.isArchived }, p.baseCurrency, p.lastUsedAccountId, p.reminder.enabled)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SmartRefs())

    private val _ui = MutableStateFlow(
        // A question left open on the last visit is closed: the entry may have changed since.
        SmartUi(chat = if (detectionId > 0) emptyList() else history.turns.map { if (it.reply is Reply.Confirm) it.copy(reply = Reply.Note(NoteKind.KEPT)) else it }),
    )
    val ui = _ui.asStateFlow()

    /** The decimal separator the user sees ("349,50"); amounts are written with it, so the screen supplies it first. */
    private val separator = CompletableDeferred<Char>()
    fun setSeparator(sep: Char) { separator.complete(sep) }

    /** Also after coming back from the AI settings. */
    fun refreshAi() = viewModelScope.launch {
        val talker = ai.talker()
        val model = LocalModel.byId(prefs.prefs.first().ai.localModel).takeIf { talker?.small == true }
        _ui.update { it.copy(aiAvailable = talker != null, model = model, online = talker?.small == false) }
    }

    /** Starts an empty conversation; the one before stays in the history. */
    fun newChat() {
        job?.cancel()
        history.startNew()
        _ui.update { it.copy(chat = emptyList(), openedFrom = null, text = "", working = false, thinkingOf = null, drafts = emptyList(), understood = false, savedIds = emptyList()) }
    }

    /** Goes on with a chat from the history. */
    fun openChat(id: Long, usedAt: Long) {
        job?.cancel()
        viewModelScope.launch {
            val turns = history.open(id)
            nextKey = maxOf(nextKey, (turns.maxOfOrNull { it.id } ?: 0) + 1)
            _ui.update { it.copy(chat = turns, openedFrom = usedAt, text = "", working = false, thinkingOf = null, drafts = emptyList(), understood = false, savedIds = emptyList()) }
        }
    }

    /** The running chat was deleted in the history. */
    fun chatsDeleted() { if (history.current == 0L && _ui.value.chat.isNotEmpty()) newChat() }

    /** [text]: the answer as shown, written once the screen has worded it. */
    fun keepTurn(turn: ChatTurn, text: String) {
        if (detectionId > 0) return
        history.turns = _ui.value.chat
        viewModelScope.launch { history.keep(turn.id, turn.said, text, turn.reply is Reply.FromAi) }
    }

    init {
        // Also when the model is switched here or a download has finished.
        viewModelScope.launch { prefs.prefs.map { it.ai }.distinctUntilChanged().collect { refreshAi() } }
        if (detectionId == 0L) viewModelScope.launch { _ui.map { it.chat }.distinctUntilChanged().collect { history.turns = it } }
        if (detectionId > 0) viewModelScope.launch {
            val d = detections.get(detectionId) ?: return@launch
            val r = refs.first { it.accounts.isNotEmpty() || it.categories.isNotEmpty() }
            val currency = CurrencyCode(d.currency)
            val zone = ZoneId.systemDefault()
            val draft = EntryDraft(
                key = nextKey++,
                type = if (d.type == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE,
                amountText = amountText(Money(d.amountMinor, currency).toMajor(), separator.await()),
                date = Instant.ofEpochMilli(d.receivedAt).atZone(zone).toLocalDate(),
                dateAssumed = false,
                categoryId = d.categoryId,
                accountId = d.accountId ?: r.accounts.singleOrNull { it.currency == d.currency }?.id,
                accountAssumed = d.accountId == null,
                note = null,
                source = "",
                merchant = d.merchant,
            )
            _ui.update { it.copy(detection = d, drafts = listOf(draft)) }
            readMessages(d, draft)
        }
    }

    /**
     * Reads the message(s) again: the rules first (they may have improved since it came in), then an
     * on-device model for what they missed. A bank message never goes to a cloud provider.
     */
    private suspend fun readMessages(d: DetectedTransactionEntity, draft: EntryDraft) {
        val messages = detections.messagesOf(d.id)
        if (messages.isEmpty()) return
        _ui.update { it.copy(messages = messages.map { m -> SourceMessage(m.sender, m.rawText.orEmpty()) }, readingMessage = true) }
        val r = refs.value
        val parsed = messages.mapNotNull { (MessageParser.parse(it.rawText.orEmpty(), it.sender, r.base) as? ParseResult.Transaction)?.parsed }
            .sortedByDescending { it.confidence }
        val best = parsed.firstOrNull()
        var merchant = parsed.firstNotNullOfOrNull { it.merchant }
        var last4 = parsed.firstNotNullOfOrNull { it.last4 }
        var income = best?.let { it.type == TransactionType.INCOME }
        var amount = best?.amount?.toMajor()
        var currency = best?.amount?.currency?.code
        var readBy: AiProviderId? = null
        if ((best == null || merchant == null || last4 == null) && ai.isAvailable(onDeviceOnly = true)) {
            val answer = ai.run(AiTasks.message(messages.first().rawText.orEmpty()), onDeviceOnly = true)
            answer?.value?.value?.let { g ->
                readBy = answer.provider
                merchant = merchant ?: g.merchant?.let(MerchantNames::tidy)
                last4 = last4 ?: g.last4
                if (best == null) { income = !g.debit; amount = g.amount; currency = g.currency ?: d.currency }
            }
        }
        val type = when (income) { true -> TransactionType.INCOME; false -> TransactionType.EXPENSE; null -> draft.type }
        val account = detections.matchAccount(r.accounts, last4, currency ?: d.currency)?.id
        val shop = merchant ?: draft.merchant
        val category = shop?.let { name ->
            fits(txRepo.suggestCategory(name), type) ?: fits(QuickEntryParser.parse(name, draft.date, catItems(emptyMap()), emptyList()).categoryId, type)
        }
        val read = amount?.let { amountText(it, separator.await()) }
        _ui.update { s ->
            s.copy(
                readingMessage = false, messageReadBy = readBy,
                // Leave alone whatever the user has already changed while the model was reading.
                drafts = s.drafts.map { cur ->
                    if (cur.key != draft.key) cur else cur.copy(
                        type = if (cur.type == draft.type) type else cur.type,
                        amountText = if (cur.amountText == draft.amountText) read ?: cur.amountText else cur.amountText,
                        merchant = if (cur.merchant == draft.merchant) shop else cur.merchant,
                        accountId = if (cur.accountId == draft.accountId) account ?: cur.accountId else cur.accountId,
                        accountAssumed = if (cur.accountId == draft.accountId && account != null) false else cur.accountAssumed,
                        categoryId = if (cur.categoryId == draft.categoryId) fits(draft.categoryId, type) ?: category else cur.categoryId,
                    )
                },
            )
        }
    }

    private var warmed = false

    fun setText(t: String) {
        _ui.update { it.copy(text = t) }
        // The model takes a moment to load: start while the user is still typing.
        if (!warmed && t.isNotBlank()) { warmed = true; viewModelScope.launch { local.warmUp() } }
    }

    /** [names]: display names by category id (default categories are string resources). */
    fun understand(names: Map<Long, String>, decimalSeparator: Char) {
        val text = _ui.value.text.trim()
        if (text.isEmpty()) return
        job?.cancel()
        job = viewModelScope.launch {
            _ui.update { it.copy(working = true, savedIds = emptyList()) }
            if (_ui.value.detection != null) correct(text, names, decimalSeparator) else converse(text, names, decimalSeparator)
        }
    }

    /** Sends a suggestion chip as if it had been typed. */
    fun ask(text: String, names: Map<Long, String>, decimalSeparator: Char) {
        setText(text)
        understand(names, decimalSeparator)
    }

    // ---- chat ----

    /**
     * Decides what a message is. What the app can do itself comes first, because it is instant and exact:
     * commands, questions about the user's money, and clear entries. Everything else is conversation and
     * belongs to the AI assistant, which may also name a command. Without one the app says so.
     */
    private suspend fun converse(text: String, names: Map<Long, String>, sep: Char) {
        val aiOn = ai.isAvailable()
        _ui.update { it.copy(aiAvailable = aiOn) }
        val waiting = (_ui.value.chat.lastOrNull()?.reply as? Reply.Confirm)?.change
        if (waiting != null) {
            if (YES.matches(text.trim())) { _ui.update { it.copy(text = "", working = false) }; return decide(true).join() }
            if (NO.matches(text.trim())) { _ui.update { it.copy(text = "", working = false) }; return decide(false).join() }
        }
        val asked = (_ui.value.chat.lastOrNull()?.reply as? Reply.Ask)?.make
        if (asked != null && NO.matches(text.trim())) return say(text, Reply.Note(NoteKind.KEPT))
        val talk = SmallTalk.read(text)
        if (talk == SmallTalk.Talk.Say(SmallTalk.Kind.DISTRESS)) return say(text, Reply.Said(SmallTalk.Kind.DISTRESS, 0))
        // "dinner 1200 split with Raj and Amit": the people are read by rules, the rest is an entry like any other.
        SplitReader.read(text)?.takeIf { r -> r.rest.any(Char::isDigit) && '?' !in text }?.let { return readEntries(text, names, sep, it) }
        // Loans, budgets, recurring payments, habits, categories, projects: the same with and without an AI.
        val today = LocalDate.now(clock)
        (MakeCommands.read(text, today) ?: asked?.let { MakeCommands.fill(it, text, today) })?.let { return make(it, text, names) }
        val isTopic = { w: String -> topicOf(listOf(w), names) != null }
        (MoneyQuestions.read(text, isTopic) ?: _ui.value.chat.lastOrNull()?.asked?.let { MoneyQuestions.followUp(text, it) })?.let { return answer(text, it, names) }
        val command = ChatCommands.read(text, LocalDate.now(clock))
        val small = ai.talker()?.takeIf { it.small }
        if (small != null) {
            // Instant and exact without the model; the rest is for it to understand.
            val clear = command == ChatCommands.Command.Undo || command is ChatCommands.Command.Reminder || command is ChatCommands.Command.SetBudget || command is ChatCommands.Command.Change && command.date != null
            if (clear) return run(command!!, text, names)
            if (looksLikeEntries(text, names) && !NOT_AN_ENTRY.containsMatchIn(text)) return readEntries(text, names, sep)
            return act(small, text, names, sep)
        }
        // "make it vegetarian" reads like "make it food", but vegetarian is no category: that's talk, not an edit.
        val onlyTalk = aiOn && command is ChatCommands.Command.Change && command.category != null && topicOf(listOf(command.category), names) == null
        if (command != null && !onlyTalk) return run(command, text, names)
        _ui.value.chat.lastOrNull()?.question?.let { SmallTalk.followUp(text, it) }?.let { return say(text, total(it, names), it) }
        when {
            talk is SmallTalk.Talk.HowMuch -> {
                // "tell me transport cost": the subject isn't always behind "on". Never answer about everything instead.
                val topic = talk.topic ?: MoneyQuestions.leftover(text).firstOrNull()
                talk.copy(topic = topic).let { say(text, total(it, names), it) }
            }
            talk == SmallTalk.Talk.Balance -> say(text, balance())
            talk == null && (!aiOn || looksLikeEntries(text, names)) -> readEntries(text, names, sep)
            // Bought something but no amount: keep the words so only the number has to be added.
            '?' !in text && BOUGHT.containsMatchIn(text) && topicOf(text.lowercase().split(Regex("\\W+")), names) != null ->
                say(text, Reply.AskAmount, keepText = true)
            aiOn -> assist(text, names, sep)
            else -> say(text, smallTalk((talk as? SmallTalk.Talk.Say)?.kind ?: SmallTalk.Kind.OTHER))
        }
    }

    /** "coffee 120, uber 90" yes; "I have 2 kids, what should I teach them?" no. */
    private fun looksLikeEntries(text: String, names: Map<Long, String>): Boolean {
        if ('?' in text) return false
        val r = refs.value
        val incomeIds = r.categories.filter { it.type == CategoryType.INCOME }.map { it.id }.toSet()
        val found = DayEntryParser.parse(text, LocalDate.now(clock), catItems(names), acctItems(), incomeIds).filter { it.amount != null }
        // Several things, each with a price: entries, even if no word is known.
        if (found.size >= 2 && found.all { it.note != null && it.amount!! >= BigDecimal.TEN }) return true
        return found.isNotEmpty() && (found.any { it.categoryId != null } || SPENT.containsMatchIn(text) || text.trim().split(Regex("\\s+")).size <= 4)
    }

    // ---- tools for the model on this phone ----

    /**
     * The model says which of the app's tools a message needs; the app looks things up, and asks before it changes any.
     * Whatever isn't about the user's money is plain conversation.
     */
    private suspend fun act(model: AiProvider, text: String, names: Map<Long, String>, sep: Char) {
        val complete: suspend (AiRequest) -> String = { withContext(Dispatchers.Default) { model.complete(it) } }
        val last = _ui.value.chat.lastOrNull()
        val r = RequestReader(complete).read(text, last?.let { t -> t.request?.let { t.said to it } }) ?: ToolRequest(Tool.CHAT)
        val cats = categories(names)
        val shown = last?.let { shownIds(it.reply) }.orEmpty()
        fun question(kind: MoneyQuestions.Kind) = MoneyQuestions.Question(kind, r.period, listOfNotNull(r.about ?: r.maybe), r.amount, r.about, r.split == ToolRequest.Split.SHOP)
        r.tool.makes?.let { kind -> return make(MakeCommands.named(MakeCommands.readAs(kind, text, LocalDate.now(clock)), r.about), text, names) }
        when (r.tool) {
            Tool.CHAT -> {
                // Only small talk, plus the figures just shown: a "delete" further up would colour every later answer.
                val history = _ui.value.chat.filter { t -> t.reply is Reply.FromAi || t === last && (t.reply is Reply.Facts || t.reply is Reply.Total || t.reply is Reply.Entries || t.reply is Reply.Balances) }
                    .map { AiTasks.Exchange(it.said, forAi(it.reply, names, figures = true)) }
                val said = SmallChat(complete).reply(text, history, prefs.prefs.first().region.ifEmpty { null }?.let { java.util.Locale.Builder().setRegion(it).build().getDisplayCountry(java.util.Locale.ENGLISH) })
                // Small models write nonsense in Hinglish; about spending, the user's own figures are the better answer.
                if (said != null && HINGLISH_SPENDING.containsMatchIn(text) && !local.isAccurate()) return answer(text, MoneyQuestions.Question(MoneyQuestions.Kind.OVERVIEW, null, emptyList()), names)
                say(text, said?.let(Reply::FromAi) ?: Reply.Note(NoteKind.NO_ANSWER))
            }
            Tool.HELP -> say(text, Reply.Help)
            Tool.COMPARE, Tool.ADVICE, Tool.AFFORD -> answer(text, question(MoneyQuestions.Kind.valueOf(r.tool.name)), names, r)
            Tool.STATUS -> when (r.of) {
                ToolRequest.Status.ACCOUNTS -> say(text, balance(), request = r)
                ToolRequest.Status.BILLS -> answer(text, question(MoneyQuestions.Kind.BILLS), names, r)
                ToolRequest.Status.LOANS -> answer(text, question(MoneyQuestions.Kind.LOANS), names, r)
                ToolRequest.Status.OVERVIEW -> answer(text, question(MoneyQuestions.Kind.OVERVIEW), names, r)
                else -> answer(text, question(MoneyQuestions.Kind.BUDGET), names, r)
            }
            Tool.TOTAL, Tool.SHOW -> {
                if (r.those && r.tool == Tool.SHOW && r.about == null && shown.isNotEmpty()) tools.rows(shown).let { return say(text, Reply.Entries(it, it.size, null, null, null), request = r) }
                when (val f = tools.find(r, cats)) {
                    is MoneyTools.Found.Unknown -> say(text, Reply.Missing(f.word, false, null, f.ideas), request = r)
                    is MoneyTools.Found.Rows -> look(text, r, f, names)
                }
            }
            Tool.ADD -> when {
                r.sample -> sampleEntries(r.entries, names, sep)
                r.entries.isEmpty() && text.none(Char::isDigit) -> say(text, Reply.AskAmount)
                else -> readEntries(text, names, sep)
            }
            Tool.DELETE -> {
                val bare = r.about == null && r.amount == null && r.period == null && (r.count == null || r.count == 1 && r.those)
                val named = r.about != null || r.amount != null || r.period != null || r.count != null || r.maybe != null
                val rows = if (bare && shown.isNotEmpty() && r.maybe == null) tools.rows(shown).let { if (r.every || THEM.containsMatchIn(text)) it else it.take(1) }
                else when (val f = tools.find(r, cats)) {
                    is MoneyTools.Found.Unknown -> return say(text, Reply.Missing(f.word, false, null, emptyList()), request = r)
                    // One unless the user said several: "delete swiggy" is the newest, "delete all swiggy" every one.
                    is MoneyTools.Found.Rows -> f.rows.take(r.count ?: if (r.every) f.rows.size else 1)
                }
                say(text, when {
                    rows.isEmpty() -> Reply.Note(NoteKind.NOT_FOUND)
                    rows.size > MAX_DELETE || r.every && !named -> Reply.Note(NoteKind.TOO_MANY)
                    rows.size == 1 -> Reply.Confirm(PendingChange.DeleteEntry(rows.single()))
                    else -> Reply.Confirm(PendingChange.DeleteEntries(rows))
                }, request = r)
            }
            Tool.CHANGE -> {
                val named = r.about != null || r.oldAmount != null || r.maybe != null || r.period != null
                val row = if (!named && shown.isNotEmpty()) tools.rows(shown).firstOrNull() else when (val f = tools.find(r, cats)) {
                    is MoneyTools.Found.Unknown -> return say(text, Reply.Missing(f.word, false, null, emptyList()), request = r)
                    is MoneyTools.Found.Rows -> f.rows.firstOrNull()
                }
                val category = r.category?.let { w -> topicOf(w.lowercase().split(Regex("[^\\p{L}]+")), names) }
                say(text, when {
                    row == null -> Reply.Note(NoteKind.NOT_FOUND)
                    row.tx.type == TransactionType.TRANSFER -> Reply.Note(NoteKind.TRANSFER)
                    r.amount == null && r.category == null -> Reply.Note(NoteKind.CHANGE_WHAT)
                    r.amount == null && fits(category?.id, row.tx.type) == null -> Reply.Note(NoteKind.NO_CATEGORY)
                    else -> Reply.Confirm(PendingChange.ChangeEntry(row, r.amount?.let { commands.money(it, CurrencyCode(row.tx.currency)) }, null, category?.takeIf { r.amount == null }))
                }, request = r)
            }
            Tool.REMIND -> run(ChatCommands.read(text, LocalDate.now(clock)) as? ChatCommands.Command.Reminder ?: ChatCommands.Command.Reminder(true, ChatCommands.time(text.lowercase())), text, names)
            // Handled above.
            Tool.BUDGET, Tool.LEND, Tool.BORROW, Tool.SETTLE, Tool.REPEAT, Tool.HABIT, Tool.CATEGORY, Tool.PROJECT -> {}
        }
    }

    /** Answers a question with the entries found for it. */
    private suspend fun look(text: String, asked: ToolRequest, f: MoneyTools.Found.Rows, names: Map<Long, String>) {
        // With the period that was really used, so "show those" lists exactly these.
        val r = asked.copy(period = f.period)
        val base = refs.value.base ?: return say(text, Reply.Note(NoteKind.FAILED))
        val label = f.subject?.about?.name
        if (f.rows.isEmpty() && label != null) return say(text, Reply.Missing(r.about ?: label, true, f.period, f.ideas), request = r)
        if (r.tool == Tool.TOTAL && r.split != null) return answer(text, MoneyQuestions.Question(MoneyQuestions.Kind.MOST, r.period, listOfNotNull(r.about), shops = r.split == ToolRequest.Split.SHOP), names, r)
        if (r.sort != ToolRequest.Sort.NEWEST && f.rows.isNotEmpty())
            return show(text, MoneyQuestions.Kind.BIGGEST, listOf(Fact.Biggest(f.rows.take(r.count ?: if (r.every) 3 else 1), f.subject?.about, f.period, r.sort == ToolRequest.Sort.SMALLEST)), null, names, r)
        val known = f.rows.filter { it.tx.baseAmountMinor != null }
        val sum = Money(known.sumOf { it.tx.baseAmountMinor ?: 0 }, base)
        if (r.tool == Tool.TOTAL) {
            val top = if (f.subject != null) null else topCategory(known.map { it.tx })
            return say(text, Reply.Total(f.period ?: SmallTalk.Period.ThisMonth, f.income == true, sum, f.rows.size, f.rows.size - known.size, f.subject?.category, top?.first, top?.let { Money(it.second, base) }, f.subject?.word), request = r)
        }
        val oneKind = f.rows.map { it.tx.type }.distinct().size == 1 && known.size == f.rows.size && (f.period != null || f.subject != null)
        say(text, Reply.Entries(f.rows.take(r.count ?: ChatCommands.MAX_SHOWN), f.rows.size, sum.takeIf { oneKind }, f.period, label), request = r)
    }

    /** The main category with the most spending, as in "where does my money go", or null when there is only one. */
    private fun topCategory(rows: List<TransactionEntity>): Pair<CategoryEntity, Long>? {
        val byId = refs.value.categories.associateBy { it.id }
        val sums = MoneyMath.top(rows) { tx -> tx.categoryId?.let { byId[it]?.parentId ?: it } }
        return if (sums.size < 2) null else sums.first().let { (id, sum) -> byId[id]?.let { it to sum } }
    }

    /** The entries an answer showed, which "it" and "those" mean. */
    private fun shownIds(r: Reply): List<Long> = when (r) {
        is Reply.Entries -> r.rows.map { it.tx.id }
        is Reply.Facts -> r.facts.flatMap { f -> when (f) { is Fact.Biggest -> f.rows.map { it.tx.id }; is Fact.LastTime -> listOf(f.row.tx.id); else -> emptyList() } }
        is Reply.Done -> (r.change as? PendingChange.ChangeEntry)?.let { listOf(it.row.tx.id) }.orEmpty()
        else -> emptyList()
    }

    /** Made-up examples the user asked for: ordinary drafts, so nothing is saved before they check and confirm them. */
    private suspend fun sampleEntries(items: List<ToolRequest.Item>, names: Map<Long, String>, sep: Char) {
        val r = refs.value
        val today = LocalDate.now(clock)
        val use = items.takeIf { it.size >= 2 } ?: SAMPLES
        val account = r.accounts.firstOrNull { it.id == r.lastAccountId }?.id ?: r.accounts.firstOrNull()?.id
        val other = r.categories.firstOrNull { it.nameResKey == "other_expense" }?.id
        val drafts = use.mapIndexed { i, x ->
            val category = fits(topicOf(x.name.lowercase().split(Regex("[^\\p{L}]+")), names)?.id, TransactionType.EXPENSE) ?: other
            EntryDraft(nextKey++, TransactionType.EXPENSE, amountText(x.amount, sep), today.minusDays((i % 3).toLong()), false, category, account, false, x.name, x.name)
        }
        _ui.update { it.copy(working = false, understood = true, text = "", readBy = AiProviderId.LOCAL, drafts = drafts) }
    }

    private fun categories(names: Map<Long, String>): MoneyFacts.Categories {
        val plain = MoneyFacts.Categories(refs.value.categories, names) { topicOf(listOf(it), names) }
        // Also "vehicle" and "travelling".
        return MoneyFacts.Categories(refs.value.categories, names) { tools.subject(it, emptyList(), plain, sure = true)?.category }
    }

    /** A question about the user's data: the app looks it up; a strong online model that may see the data adds a comment where one is asked for. */
    private suspend fun answer(text: String, q: MoneyQuestions.Question, names: Map<Long, String>, request: ToolRequest? = null) {
        val facts = money.answer(q, categories(names))
        (facts.singleOrNull() as? Fact.Never)?.let { return say(text, Reply.Missing(it.about.name, false, null, emptyList()), request = request) }
        show(text, q.kind, facts, q, names, request ?: requestOf(q))
    }

    /** A question the rules understood, as a request, so the model can follow on from it. */
    private fun requestOf(q: MoneyQuestions.Question): ToolRequest? = when (q.kind) {
        MoneyQuestions.Kind.BIGGEST -> ToolRequest(Tool.SHOW, q.on, period = q.period ?: SmallTalk.Period.ThisMonth, sort = ToolRequest.Sort.BIGGEST)
        MoneyQuestions.Kind.MOST -> ToolRequest(Tool.TOTAL, q.on, period = q.period ?: SmallTalk.Period.ThisMonth, split = if (q.shops) ToolRequest.Split.SHOP else ToolRequest.Split.CATEGORY)
        MoneyQuestions.Kind.COMPARE, MoneyQuestions.Kind.AVERAGE -> ToolRequest(Tool.COMPARE, q.on, period = q.period ?: SmallTalk.Period.ThisMonth)
        MoneyQuestions.Kind.LAST_TIME -> ToolRequest(Tool.SHOW, q.on ?: q.words.lastOrNull(), count = 1)
        MoneyQuestions.Kind.BUDGET -> ToolRequest(Tool.STATUS, of = ToolRequest.Status.BUDGET)
        else -> null
    }

    /** Shows facts; the model puts them in its own words where that is checked to agree. */
    private suspend fun show(text: String, kind: MoneyQuestions.Kind, facts: List<Fact>, q: MoneyQuestions.Question?, names: Map<Long, String>, request: ToolRequest?) {
        val open = kind in setOf(MoneyQuestions.Kind.ADVICE, MoneyQuestions.Kind.OVERVIEW, MoneyQuestions.Kind.AFFORD) && facts.none { it is Fact.Nothing || it is Fact.Never }
        // The model on this phone answers from the facts; the 0.8B one only the questions it can handle.
        val accurate = local.isAccurate()
        val lead = if (ai.talker()?.small == true && kind in (if (accurate) ACCURATE_KINDS else STANDARD_KINDS) && facts.none { it is Fact.Nothing || it is Fact.Never }) {
            val given = facts.filter { it !is Fact.Tip && it !is Fact.Loans }.take(if (accurate) 5 else 2)
            SmallChat { withContext(Dispatchers.Default) { local.complete(it) } }.fromFacts(text, given.map { it.forAi() }) { AnswerCheck.agrees(it, text, given) }
        } else null
        val talker = if (open && prefs.prefs.first().ai.cloudSeesData) ai.talker()?.takeUnless { it.small } else null
        val words = talker?.let { (talkTo(it, text, names, facts) as? AiTasks.Answer.Say)?.text }
        say(text, Reply.Facts(if (words == null) facts else facts.filter { it !is Fact.Tip }.ifEmpty { facts }, words, lead), asked = q, request = request)
    }

    /** Asks the user's own online model. It gets figures only when they allowed it. */
    private suspend fun talkTo(talker: AiProvider, text: String, names: Map<Long, String>, about: List<Fact> = emptyList()): AiTasks.Answer? {
        val sees = prefs.prefs.first().ai.cloudSeesData
        val facts = if (sees) (about + money.overview(categories(names))).filter { it !is Fact.Nothing && it !is Fact.Loans && it !is Fact.Tip }.map { it.forAi() }.distinct() else emptyList()
        val before = _ui.value.chat.takeLast(FOR_AI).map { AiTasks.Exchange(it.said, forAi(it.reply, names, figures = sees)) }
        return ai.runWith(talker, AiTasks.assistant(text, before, LocalDate.now(clock), refs.value.categories.map { names[it.id] ?: it.name }.distinct(), facts))
    }

    private suspend fun assist(text: String, names: Map<Long, String>, sep: Char) {
        val today = LocalDate.now(clock)
        val talker = ai.talker()
        val answer = if (talker == null) null else if (talker.small) {
            val before = _ui.value.chat.takeLast(FOR_AI).map { AiTasks.Exchange(it.said, forAi(it.reply, names, figures = true)) }
            SmallChat { withContext(Dispatchers.Default) { talker.complete(it) } }.answer(text, before, today) { topicOf(listOf(it), names) != null }
        } else {
            talkTo(talker, text, names)
        }
        // Small models write nonsense in Hinglish; about spending, the user's own figures are the better answer.
        if (talker?.small == true && !local.isAccurate() && answer is AiTasks.Answer.Say && HINGLISH_SPENDING.containsMatchIn(text))
            return answer(text, MoneyQuestions.Question(MoneyQuestions.Kind.OVERVIEW, null, emptyList()), names)
        when (val a = answer) {
            is AiTasks.Answer.Say -> say(text, Reply.FromAi(a.text))
            is AiTasks.Answer.Do -> run(a.command, text, names)
            is AiTasks.Answer.Make -> make(MakeCommands.named(MakeCommands.readAs(a.kind, text, today), a.about), text, names)
            is AiTasks.Answer.Total -> say(text, total(a.question, names), a.question)
            AiTasks.Answer.Balance -> say(text, balance())
            AiTasks.Answer.Add -> readEntries(text, names, sep)
            null -> say(text, Reply.Note(NoteKind.NO_ANSWER))
        }
    }

    /**
     * Earlier answers as the assistant may see them. The model on this phone gets the figures the app showed, so it
     * can talk about them; an online one gets its own words only, unless the user let it see their data.
     */
    private fun forAi(r: Reply, names: Map<Long, String>, figures: Boolean): String = when {
        figures && r is Reply.Facts -> (r.facts.filter { it !is Fact.Loans }.map { it.forAi() } + listOfNotNull(r.words)).joinToString(" ").ifEmpty { forAi(r) }
        figures && r is Reply.Total -> {
            val about = r.category?.let { names[it.id] ?: it.name } ?: r.word
            "You ${if (r.income) "received" else "spent"} ${figure(r.money)}${about?.let { " on $it" }.orEmpty()} ${r.period.words()} (${r.count} entries)." +
                if (r.top != null && r.topMoney != null) " Most went to ${names[r.top.id] ?: r.top.name}: ${figure(r.topMoney)}." else ""
        }
        figures && r is Reply.Balances -> "You have ${r.totals.joinToString(" and ") { figure(it) }} in ${r.accounts} accounts."
        figures && r is Reply.Entries -> "Your entries: " + r.rows.take(5).joinToString(", ") { row ->
            (row.tx.merchant ?: row.tx.note ?: row.tx.categoryId?.let { names[it] } ?: "entry") + " " + figure(Money(row.tx.amountMinor, CurrencyCode(row.tx.currency)))
        } + "."
        else -> forAi(r)
    }

    private fun figure(m: Money) = m.toMajor().stripTrailingZeros().toPlainString() + " " + m.currency.code

    private fun SmallTalk.Period.words() = when (this) {
        SmallTalk.Period.Today -> "today"
        SmallTalk.Period.Yesterday -> "yesterday"
        SmallTalk.Period.ThisWeek -> "this week"
        SmallTalk.Period.LastWeek -> "last week"
        SmallTalk.Period.ThisMonth -> "this month"
        SmallTalk.Period.LastMonth -> "last month"
        SmallTalk.Period.ThisYear -> "this year"
        is SmallTalk.Period.LastDays -> "in the last $days days"
        is SmallTalk.Period.Month -> "in " + java.time.Month.of(month).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
    }

    private fun forAi(r: Reply): String = when (r) {
        is Reply.FromAi -> r.text
        is Reply.Facts -> r.words ?: "(The app showed them the figures.)"
        is Reply.Total, is Reply.Balances -> "(The app showed them the total.)"
        is Reply.Entries -> "(The app showed them a list of entries.)"
        is Reply.Confirm -> "(The app asked them to confirm a change.)"
        is Reply.Done -> "(The app did it.)"
        Reply.AskAmount -> "How much was it?"
        is Reply.Ask -> "(The app asked for a missing detail.)"
        else -> "(The app answered.)"
    }

    /** Without an AI assistant: a fixed line once, then plainly what works. The same line never comes twice. */
    private fun smallTalk(kind: SmallTalk.Kind): Reply {
        val before = _ui.value.chat.count { (it.reply as? Reply.Said)?.kind == kind }
        return if (kind == SmallTalk.Kind.OTHER || before >= 1) Reply.Note(NoteKind.NEEDS_AI) else Reply.Said(kind, nextKey.toInt())
    }

    private suspend fun say(text: String, reply: Reply, question: SmallTalk.Talk.HowMuch? = null, keepText: Boolean = false, asked: MoneyQuestions.Question? = null, request: ToolRequest? = null) {
        val nudge = if (reply is Reply.Said && reply.kind == SmallTalk.Kind.HELLO && _ui.value.chat.none { it.nudge != null }) nudge() else null
        val turn = ChatTurn(nextKey++, text, reply, nudge, question, asked, request)
        _ui.update { it.copy(working = false, text = if (keepText) "$text " else "", drafts = emptyList(), understood = false, chat = (it.chat + turn).takeLast(MAX_TURNS)) }
    }

    private suspend fun balance(): Reply {
        val accounts = accountRepo.observeWithBalances().first()
        val base = refs.value.base?.code
        val totals = accounts.groupBy { it.account.currency }.toList().sortedBy { (c, _) -> if (c == base) "" else c }
            .map { (c, list) -> Money(list.sumOf { it.balanceMinor }, CurrencyCode(c)) }
        return Reply.Balances(totals, accounts.size)
    }

    // ---- commands ----

    /** Takes back the last change made here. */
    private var lastUndo: (suspend () -> Unit)? = null

    /** Sets up a loan, budget, recurring payment and so on: asks for what's missing, then for the user's yes. */
    private suspend fun make(m: MakeCommands.Make, text: String, names: Map<Long, String>) {
        val r = refs.value
        val base = r.base ?: return say(text, Reply.Note(NoteKind.FAILED))
        val known = MakeRunner.Known(base, r.accounts, r.lastAccountId, r.categories, names) { w -> topicOf(listOf(w), names) }
        // An account named earlier ("from hdfc") still counts once the missing part is there.
        val said = _ui.value.chat.takeLastWhile { it.reply is Reply.Ask }.joinToString(" ") { it.said } + " " + text
        say(text, maker.prepare(m, said, known))
    }

    private suspend fun run(c: ChatCommands.Command, text: String, names: Map<Long, String>) {
        fun note(k: NoteKind) = Reply.Note(k)
        fun idsOf(word: String): Set<Long> = topicOf(listOf(word.lowercase()), names)?.let { withChildren(it) }.orEmpty()
        val base = refs.value.base
        val reply = when (c) {
            is ChatCommands.Command.Delete -> commands.find(c.which, ::idsOf)?.let { Reply.Confirm(PendingChange.DeleteEntry(it)) } ?: note(NoteKind.NOT_FOUND)
            is ChatCommands.Command.Change -> {
                val row = commands.find(c.which, ::idsOf)
                val category = c.category?.let { w -> topicOf(w.lowercase().split(Regex("[^\\p{L}]+")), names) }
                when {
                    row == null -> note(NoteKind.NOT_FOUND)
                    row.tx.type == TransactionType.TRANSFER -> note(NoteKind.TRANSFER)
                    c.category != null && fits(category?.id, row.tx.type) == null -> note(NoteKind.NO_CATEGORY)
                    else -> Reply.Confirm(PendingChange.ChangeEntry(row, c.amount?.let { commands.money(it, CurrencyCode(row.tx.currency)) }, c.date, category))
                }
            }
            is ChatCommands.Command.Show -> entries(c, names)
            is ChatCommands.Command.SetBudget -> {
                val category = c.topic?.let { w -> topicOf(w.lowercase().split(Regex("[^\\p{L}]+")), names) }
                val money = base?.let { commands.money(c.amount, it) }
                when {
                    money == null -> note(NoteKind.FAILED)
                    c.topic != null && fits(category?.id, TransactionType.EXPENSE) == null -> note(NoteKind.NO_CATEGORY)
                    else -> Reply.Confirm(PendingChange.SetBudget(money, category, commands.budget(category)?.let { Money(it.amountMinor, base) }))
                }
            }
            is ChatCommands.Command.Reminder -> Reply.Confirm(PendingChange.SetReminder(c.on, c.minuteOfDay ?: prefs.prefs.first().reminder.minuteOfDay))
            ChatCommands.Command.Undo -> {
                val undo = lastUndo
                lastUndo = null
                if (undo == null) note(NoteKind.NOTHING_TO_UNDO) else { undo(); scheduler.checkBudgetsSoon(); note(NoteKind.UNDONE) }
            }
            ChatCommands.Command.NotHere -> note(NoteKind.NOT_HERE)
        }
        say(text, reply)
    }

    /** The user's answer to the last confirmation. */
    fun decide(yes: Boolean): Job = viewModelScope.launch {
        val turn = _ui.value.chat.lastOrNull() ?: return@launch
        val change = (turn.reply as? Reply.Confirm)?.change ?: return@launch
        // Replace the question first, so a double tap can't run it twice.
        fun answer(r: Reply) = _ui.update { s -> s.copy(chat = s.chat.map { if (it.id == turn.id) it.copy(reply = r) else it }) }
        if (!yes) return@launch answer(Reply.Note(NoteKind.KEPT))
        answer(Reply.Done(change))
        val undo = if (change is NewThing) maker.apply(change) else commands.apply(change)
        if (undo == null) return@launch answer(Reply.Note(NoteKind.FAILED))
        lastUndo = undo
        scheduler.checkBudgetsSoon()
        if (change is NewThing.Repeat) scheduler.catchUp() // an entry due today is made right away
        if (change is NewThing) scheduler.refreshWidgets()
        val deleted = change is PendingChange.DeleteEntry || change is PendingChange.DeleteEntries
        toasts.show(if (deleted) ToastKind.DELETED else ToastKind.SAVED, if (deleted) R.string.tx_deleted else if (change is NewThing) R.string.toast_made else R.string.toast_updated, onUndo = {
            undo()
            lastUndo = null
            scheduler.checkBudgetsSoon()
            answer(Reply.Note(NoteKind.UNDONE))
        })
    }

    private suspend fun entries(c: ChatCommands.Command.Show, names: Map<Long, String>): Reply {
        val today = LocalDate.now(clock)
        val (from, to) = c.period?.let { range(it) } ?: (today.minusDays(365) to today)
        val ids = c.topic?.let { t -> topicOf(t.lowercase().split(Regex("[^\\p{L}]+")), names)?.let { withChildren(it) } }.orEmpty()
        val rows = txRepo.rowsBetween(from, to)
            .filter { r -> c.income == null || r.tx.lendBorrowId == null && r.tx.type == if (c.income) TransactionType.INCOME else TransactionType.EXPENSE }
            .filter { r -> c.topic == null || commands.matches(r, c.topic, ids) }
            .asReversed()
        val kind = rows.map { it.tx.type }.distinct().singleOrNull()
        val base = refs.value.base
        // A sum only where it means something: a chosen period or topic, one kind, everything convertible.
        val sum = if ((c.period != null || c.topic != null) && base != null && kind != null && kind != TransactionType.TRANSFER && rows.all { it.tx.baseAmountMinor != null })
            Money(rows.sumOf { it.tx.baseAmountMinor ?: 0 }, base) else null
        return Reply.Entries(rows.take(c.count), rows.size, sum, c.period, c.topic)
    }

    private fun withChildren(c: CategoryEntity): Set<Long> = refs.value.categories.filter { it.id == c.id || it.parentId == c.id }.map { it.id }.toSet()

    /** The category a word names exactly ("food", "uber"), or null. */
    private fun topicOf(words: List<String>, names: Map<Long, String>): CategoryEntity? {
        val items = catItems(names)
        val id = words.filter { it.length >= 3 }.firstNotNullOfOrNull { w ->
            items.firstOrNull { item -> item.names.any { n -> n.lowercase().split(' ', '&', '-').any { it == w } } }?.id
        }
        return refs.value.categories.firstOrNull { it.id == id }
    }

    private suspend fun range(period: SmallTalk.Period): Pair<LocalDate, LocalDate> {
        val p = prefs.prefs.first()
        val today = LocalDate.now(clock)
        val week = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(p.firstDayOfWeek ?: RegionDefaults.firstDayOfWeekFor(p.region.ifEmpty { "US" })))
        val month = Periods.monthContaining(today, p.monthStartDay)
        return when (period) {
            SmallTalk.Period.Today -> today to today
            SmallTalk.Period.Yesterday -> today.minusDays(1) to today.minusDays(1)
            SmallTalk.Period.ThisWeek -> week to today
            SmallTalk.Period.LastWeek -> week.minusDays(7) to week.minusDays(1)
            SmallTalk.Period.ThisMonth -> month.start to today
            SmallTalk.Period.LastMonth -> Periods.monthContaining(month.start.minusDays(1), p.monthStartDay).let { it.start to it.endInclusive }
            SmallTalk.Period.ThisYear -> today.withDayOfYear(1) to today
            is SmallTalk.Period.LastDays -> today.minusDays(period.days - 1L) to today
            is SmallTalk.Period.Month -> Periods.namedMonth(period.month, today, p.monthStartDay).let { it.start to it.endInclusive }
        }
    }

    private suspend fun total(q: SmallTalk.Talk.HowMuch, names: Map<Long, String>): Reply {
        val p = prefs.prefs.first()
        val base = p.baseCurrency ?: return Reply.Said(SmallTalk.Kind.OTHER, 0)
        val (from, to) = range(q.period)
        val type = if (q.income) TransactionType.INCOME else TransactionType.EXPENSE
        val category = q.topic?.let { tools.subject(it, emptyList(), categories(names))?.category }
        // "how much on biscuits": no category, so look in notes and shop names instead of answering with everything.
        val word = q.topic?.takeIf { category == null }
        val cats = refs.value.categories.associateBy { it.id }
        // Like the calendar totals: loan payments don't count, entries without a rate are only mentioned.
        val rows = txRepo.rowsBetween(from, to).map { it.tx }.filter { it.type == type && it.lendBorrowId == null }
            .filter { category == null || it.categoryId == category.id || cats[it.categoryId]?.parentId == category.id }
            .filter { tx -> word == null || listOfNotNull(tx.merchant, tx.note).any { it.contains(word, ignoreCase = true) } }
        val known = rows.filter { it.baseAmountMinor != null }
        val top = if (category == null && word == null) topCategory(known) else null
        return Reply.Total(
            q.period, q.income, Money(known.sumOf { it.baseAmountMinor ?: 0 }, base), rows.size, rows.size - known.size,
            category, top?.first, top?.let { Money(it.second, base) }, word,
        )
    }

    private suspend fun streakDays(): Pair<Boolean, Int> {
        val today = LocalDate.now(clock)
        val days = txRepo.loggedDays(today.minusDays(400), today)
        return (today in days) to SmallTalk.streak(days, today)
    }

    private suspend fun nudge(): Nudge? {
        val (loggedToday, streak) = streakDays()
        return when {
            loggedToday -> if (streak >= 2) Nudge.Streak(streak) else null
            streak >= 2 -> Nudge.KeepStreak(streak)
            else -> Nudge.StartToday
        }
    }

    fun cancel() { job?.cancel(); _ui.update { it.copy(working = false, thinkingOf = null) } }

    private fun catItems(names: Map<Long, String>) = refs.value.categories.map { c ->
        QuickEntryParser.NamedItem(c.id, listOfNotNull(names[c.id], c.name) + (c.nameResKey?.let { CategoryKeywords.byKey[it].orEmpty() + CategoryKeywords.broad[it].orEmpty() } ?: emptyList()))
    }

    private fun acctItems() = refs.value.accounts.map { QuickEntryParser.AccountItem(it.id, it.name, it.type) }

    private fun typeOf(categoryId: Long?) = refs.value.categories.firstOrNull { it.id == categoryId }?.type

    /** A category is kept only if it is of the entry's kind. */
    private fun fits(categoryId: Long?, type: TransactionType): Long? = categoryId?.takeIf {
        typeOf(it) == if (type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
    }

    private fun amountText(a: BigDecimal?, sep: Char) = a?.stripTrailingZeros()?.toPlainString()?.replace('.', sep).orEmpty()

    /** The category of the newest entry with the same note or shop. */
    private suspend fun categoryBefore(name: String): Long? {
        val today = LocalDate.now(clock)
        return txRepo.rowsBetween(today.minusDays(400), today).lastOrNull { r -> r.tx.categoryId != null && listOfNotNull(r.tx.note, r.tx.merchant).any { it.trim().equals(name.trim(), ignoreCase = true) } }?.tx?.categoryId
    }

    private suspend fun readEntries(message: String, names: Map<Long, String>, sep: Char, split: SplitReader.Read? = null) {
        val text = split?.rest ?: message
        val r = refs.value
        val today = LocalDate.now(clock)
        val incomeIds = r.categories.filter { it.type == CategoryType.INCOME }.map { it.id }.toSet()
        val rules = DayEntryParser.parse(text, today, catItems(names), acctItems(), incomeIds)
        var readBy: AiProviderId? = null
        var entries: List<DayEntryParser.Draft> = rules
        val thought = mutableSetOf<DayEntryParser.Draft>()
        val phone = ai.talker()?.takeIf { it.small }
        if (phone != null) {
            val thinker = EntryThinker { withContext(Dispatchers.Default) { phone.complete(it) } }
            val found = thinker.split(text)
            if (found != null) {
                readBy = phone.id
                entries = EntryThinker.pair(found, rules, text).map { (g, m, sure) ->
                    if (g == null) return@map m!!
                    // The rules know days and accounts better; the model knows better what the thing is.
                    val type = if (g.income || m?.type == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE
                    val note = g.name?.replaceFirstChar { it.uppercase() } ?: m?.note
                    val known = g.name?.let { QuickEntryParser.parse(it, today, catItems(names), emptyList()).categoryId } ?: m?.categoryId.takeIf { sure }
                    DayEntryParser.Draft(type, g.amount, m?.date ?: today.minusDays(1).takeIf { g.yesterday }, fits(known, type), m?.accountId, note, m?.source?.takeIf { sure } ?: listOfNotNull(g.name, g.amount.toPlainString()).joinToString(" "))
                }
            }
            entries = entries.map { d ->
                val name = d.note
                if (d.categoryId != null || name == null) return@map d
                // The way the user filed it last time, else think about it.
                fits(categoryBefore(name), d.type)?.let { return@map d.copy(categoryId = it) }
                if (d.type == TransactionType.INCOME) return@map d
                _ui.update { it.copy(thinkingOf = name) }
                val options = r.categories.filter { it.type == CategoryType.EXPENSE }.map { EntryThinker.Option(it.id, names[it.id] ?: it.name, it.nameResKey) }
                thinker.category(name, options)?.let { o -> d.copy(categoryId = o.id).also { thought += it } } ?: d
            }
            _ui.update { it.copy(thinkingOf = null) }
        } else if (ai.isAvailable()) {
            val catName = { c: CategoryEntity -> names[c.id] ?: c.name }
            val answer = ai.run(AiTasks.dayEntries(text, today, r.categories.map(catName).distinct(), r.accounts.map { it.name }.distinct()))
            if (answer != null) {
                readBy = answer.provider
                val used = mutableSetOf<Int>()
                entries = answer.value.map { g ->
                    // The rules' reading of the same amount fills what the model left out.
                    val i = rules.indices.firstOrNull { it !in used && rules[it].amount?.compareTo(g.amount) == 0 }
                    val m = i?.let { used += it; rules[it] }
                    val type = if (g.income) TransactionType.INCOME else TransactionType.EXPENSE
                    DayEntryParser.Draft(
                        type = type,
                        amount = g.amount,
                        date = g.date ?: m?.date,
                        categoryId = fits(g.category?.let { n -> r.categories.firstOrNull { catName(it) == n }?.id }, type) ?: fits(m?.categoryId, type),
                        accountId = g.account?.let { n -> r.accounts.firstOrNull { it.name == n }?.id } ?: m?.accountId,
                        note = g.note ?: m?.note,
                        source = m?.source ?: g.note.orEmpty(), merchant = g.merchant,
                    )
                } + rules.filterIndexed { i, d -> i !in used && d.amount != null && answer.value.none { it.amount.compareTo(d.amount) == 0 } }
            }
        }
        val fallbackAccount = r.accounts.firstOrNull { it.id == r.lastAccountId }?.id ?: r.accounts.firstOrNull()?.id
        val accountNames = r.accounts.map { it.name }
        val drafts = entries.map { d ->
            // The words of this entry; with only one entry, the whole message.
            val payee = d.merchant ?: PayeeReader.read(if (entries.size == 1) text else d.source, accountNames)
            EntryDraft(
                key = nextKey++, type = d.type, amountText = amountText(d.amount, sep),
                date = d.date ?: today, dateAssumed = d.date == null,
                categoryId = fits(d.categoryId, d.type) ?: payee?.let { fits(txRepo.suggestCategory(it), d.type) }, merchant = payee,
                accountId = d.accountId ?: fallbackAccount, accountAssumed = d.accountId == null,
                note = d.note, source = d.source, categoryAssumed = d in thought,
                split = split?.split?.takeIf { d.type == TransactionType.EXPENSE },
            )
        }
        if (drafts.isEmpty()) return say(message, Reply.Note(if (ai.isAvailable()) NoteKind.NO_ANSWER else NoteKind.NEEDS_AI))
        _ui.update { it.copy(working = false, understood = true, readBy = readBy, drafts = drafts) }
    }

    private companion object {
        const val MAX_TURNS = 300
        /** How much of the conversation an AI gets to see. */
        const val FOR_AI = 30
        val STANDARD_KINDS = setOf(MoneyQuestions.Kind.COMPARE, MoneyQuestions.Kind.BIGGEST, MoneyQuestions.Kind.AFFORD)
        /** Not the loans: who owes whom is easily turned around, and that can't be checked well. */
        val ACCURATE_KINDS = MoneyQuestions.Kind.entries.toSet() - MoneyQuestions.Kind.LOANS
        const val MAX_DELETE = 20
        /** Amounts in these belong to a command or a question, not to a new entry. */
        val NOT_AN_ENTRY = Regex("(?i)\\b(not|limit|budget|afford|delete|del|remove|erase|change|edit|update|correct|make it|it was|can i|should i|show|find|total|how|last|hata\\w*|kar ?do)\\b")
        val THEM = Regex("(?i)\\b(them|those|these|all|both|unko|inko|sab)\\b")
        val SAMPLES = listOf("lunch" to 120, "bus" to 30, "tea" to 20).map { (n, a) -> ToolRequest.Item(n, BigDecimal(a)) }
        val HINGLISH_SPENDING = Regex("(?i)\\bkharch\\w*\\b")
val YES = Regex("(?i)(yes|yeah|yep|yup|ok|okay|sure|do it|confirm|haan?|ha|ji)[.! ]*(please|delete( it)?|change( it)?|do it)?[.!]*")
        val NO = Regex("(?i)(no|nope|nah|don'?t|cancel|stop|keep( it)?|nahi)[.! ]*(thanks?|thank you)?[.!]*")
        val BOUGHT = Regex("(?i)\\b(had|bought|ate|got|took|paid|ordered|spent|booked|went|filled|recharged)\\b")
        val SPENT = Regex("(?i)\\b(spent|paid|bought|got|received|earned|salary|cost|rs|inr|rupees)\\b|[₹$€£]")
    }

    private val incomeWords = setOf("income", "refund", "refunded", "credit", "credited", "received", "cashback", "salary")
    private val expenseWords = setOf("expense", "spent", "paid", "debit", "debited", "purchase", "bought")

    private val SHOP_IS = Regex("(?i)\\b(?:merchant|shop|store|payee|name)\\s*(?:name\\s*)?(?:is|was|should be|=|:)\\s*([^,;\\n]+)")

    private suspend fun correct(text: String, names: Map<Long, String>, sep: Char) {
        val current = _ui.value.drafts.firstOrNull() ?: return run { _ui.update { it.copy(working = false) } }
        val r = refs.value
        val today = LocalDate.now(clock)
        val q = QuickEntryParser.parse(text, today, catItems(names), acctItems())
        val words = text.lowercase().split(Regex("\\W+")).toSet()
        var type = when {
            words.any { it in incomeWords } -> TransactionType.INCOME
            words.any { it in expenseWords } -> TransactionType.EXPENSE
            else -> current.type
        }
        var amount = q.amount
        var categoryId = q.categoryId
        var accountId = q.accountId
        var date = q.date
        var note: String? = null
        var readBy: AiProviderId? = null
        if (ai.isAvailable()) {
            val catName = { c: CategoryEntity -> names[c.id] ?: c.name }
            val describe = buildString {
                append("type=").append(current.type.name.lowercase())
                append(", amount=").append(current.amountText.replace(sep, '.'))
                r.categories.firstOrNull { it.id == current.categoryId }?.let { append(", category=").append(catName(it)) }
                r.accounts.firstOrNull { it.id == current.accountId }?.let { append(", account=").append(it.name) }
                append(", date=").append(current.date)
            }
            val answer = ai.run(AiTasks.correction(describe, text, today, r.categories.map(catName).distinct(), r.accounts.map { it.name }.distinct()))
            answer?.value?.let { c ->
                readBy = answer.provider
                c.income?.let { type = if (it) TransactionType.INCOME else TransactionType.EXPENSE }
                c.amount?.let { amount = it }
                c.category?.let { n -> categoryId = r.categories.firstOrNull { catName(it) == n }?.id ?: categoryId }
                c.account?.let { n -> accountId = r.accounts.firstOrNull { it.name == n }?.id ?: accountId }
                c.date?.let { date = it }
                note = c.note
            }
        }
        // "merchant is Sharma Store"
        val merchant = SHOP_IS.find(text)?.groupValues?.get(1)?.trim()?.takeIf { it.length >= 2 }
        val fixed = current.copy(
            type = type,
            merchant = merchant ?: current.merchant,
            amountText = amount?.let { amountText(it, sep) } ?: current.amountText,
            categoryId = fits(categoryId, type) ?: fits(current.categoryId, type),
            accountId = accountId ?: current.accountId,
            accountAssumed = if (accountId != null) false else current.accountAssumed,
            date = date ?: current.date,
            note = note ?: current.note,
        )
        _ui.update { it.copy(working = false, understood = true, readBy = readBy, drafts = listOf(fixed)) }
    }

    fun edit(key: Long, change: (EntryDraft) -> EntryDraft) =
        _ui.update { s -> s.copy(drafts = s.drafts.map { if (it.key == key) change(it) else it }) }

    fun remove(key: Long) = _ui.update { s -> s.copy(drafts = s.drafts.filterNot { it.key == key }) }

    fun addBlank() = _ui.update { s ->
        val r = refs.value
        s.copy(drafts = s.drafts + EntryDraft(
            nextKey++, TransactionType.EXPENSE, "", LocalDate.now(clock), false, null,
            r.accounts.firstOrNull { it.id == r.lastAccountId }?.id ?: r.accounts.firstOrNull()?.id, false, null, "",
        ))
    }

    fun currencyOf(accountId: Long?) = refs.value.accounts.firstOrNull { it.id == accountId }?.let { CurrencyCode(it.currency) }

    fun amountOf(d: EntryDraft, sep: Char): Money? {
        val c = currencyOf(d.accountId) ?: return null
        return (AmountParser.parse(d.amountText, c, sep) as? AmountParser.Result.Ok)?.money?.takeIf { it.minor > 0 }
    }

    /** What still has to be answered before saving: amount, category and account. */
    fun missing(d: EntryDraft, sep: Char): Int =
        listOf(amountOf(d, sep) == null && d.accountId != null || d.amountText.isBlank(), d.categoryId == null, d.accountId == null, !splitWorks(d, sep)).count { it }

    /** Nobody named yet, or typed shares that leave nothing: the user has to look at it. */
    fun splitWorks(d: EntryDraft, sep: Char): Boolean {
        val s = d.split?.takeIf { d.type == TransactionType.EXPENSE } ?: return true
        return s.people.isNotEmpty() && amountOf(d, sep)?.let { SplitMath.shares(it.minor, s) != null } != false
    }

    /** Before the confirmation: which drafts look like entries the user already has. */
    fun checkTwins(sep: Char) = viewModelScope.launch {
        val twins = _ui.value.drafts.filter { d ->
            val m = amountOf(d, sep) ?: return@filter false
            txRepo.hasSameDayTwin(d.type, m, d.date)
        }.map { it.key }.toSet()
        _ui.update { it.copy(twins = twins) }
    }

    private var saving = false
    private var savedTurn: Long? = null

    /** [categoryNames]: display names, for the friends' shares of an entry without a note. */
    fun save(sep: Char, categoryNames: Map<Long, String> = emptyMap()) {
        if (saving) return
        val s = _ui.value
        val r = refs.value
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(clock.withZone(zone))
        val det = s.detection
        val splits = s.drafts.map { d -> d.split?.takeIf { d.type == TransactionType.EXPENSE } }
        val entities = s.drafts.mapIndexed { i, d ->
            val whole = amountOf(d, sep) ?: return
            val amount = splits[i]?.let { Money((SplitMath.shares(whole.minor, it) ?: return).mine, whole.currency) } ?: whole
            val input = TransactionInput(
                type = d.type, amount = amount, accountId = d.accountId ?: return,
                categoryId = d.categoryId, note = d.note?.ifBlank { null },
                merchant = d.merchant?.trim()?.ifEmpty { null }, paymentMode = det?.paymentMode,
                date = d.date, source = det?.source ?: TransactionSource.MANUAL,
            )
            when (val b = TransactionBuilder.build(input, r.base ?: amount.currency, zone, now)) {
                is BuildResult.Ok -> b.entity
                is BuildResult.Error -> return
            }
        }
        saving = true
        viewModelScope.launch {
            val ids = entities.mapIndexed { i, e ->
                val split = splits[i] ?: return@mapIndexed txRepo.save(e)
                lending.saveSplit(e, emptyList(), amountOf(s.drafts[i], sep)!!, split, e.note ?: e.merchant ?: categoryNames[e.categoryId])
            }
            if (det != null) ids.firstOrNull()?.let { detections.markAccepted(det.id, it) }
            s.drafts.lastOrNull()?.accountId?.let { prefs.setLastUsedAccount(it) }
            scheduler.checkBudgetsSoon()
            val streak = if (det == null) streakDays().second else 0
            // Into the conversation, so its history tells what came of the message.
            val turn = if (det != null) null else ChatTurn(
                nextKey++, s.text.trim().ifEmpty { s.drafts.joinToString(", ") { d -> d.source }.ifBlank { "+" } },
                Reply.Saved(entities.mapIndexed { i, e -> Reply.Saved.Item(e.note ?: e.merchant, e.categoryId, Money(e.amountMinor, CurrencyCode(e.currency)), splits[i]?.people?.joinToString(", ") { it.name }) }), null,
            )
            savedTurn = turn?.id
            _ui.update { it.copy(savedIds = ids, streak = streak, chat = it.chat + listOfNotNull(turn)) }
            saving = false
        }
    }

    /** Takes the saved entries back out (soft delete) and keeps the drafts for another try. */
    fun undo() {
        val ids = _ui.value.savedIds
        viewModelScope.launch {
            ids.forEach { txRepo.delete(it) }
            _ui.value.detection?.let { detections.reopen(it.id) }
            scheduler.checkBudgetsSoon()
            val turn = savedTurn
            savedTurn = null
            _ui.update { s -> s.copy(savedIds = emptyList(), chat = s.chat.filterNot { it.id == turn }) }
            if (turn != null) history.forget(turn)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartAddScreen(onBack: () -> Unit, onAiSettings: () -> Unit, onReminder: () -> Unit = {}, onOpenTx: (Long) -> Unit = {}, vm: SmartAddViewModel = hiltViewModel()) {
    val s by vm.ui.collectAsStateWithLifecycle()
    val refs by vm.refs.collectAsStateWithLifecycle()
    val res = LocalResources.current
    val f = LocalFormatting.current
    val sep = f.money.decimalSeparator
    LaunchedEffect(sep) { vm.setSeparator(sep) }
    LifecycleResumeEffect(Unit) { vm.refreshAi(); onPauseOrDispose { } }
    val names = remember(refs.categories) { refs.categories.associate { it.id to categoryName(it, res) } }
    val fixing = s.detection != null
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showModels by rememberSaveable { mutableStateOf(false) }
    if (!fixing) s.chat.forEach { t -> androidx.compose.runtime.key(t.id) { KeepTurn(t, names, vm::keepTurn) } }
    var confirm by rememberSaveable { mutableStateOf(false) }
    val questions = s.drafts.sumOf { vm.missing(it, sep) }
    val width = Modifier.widthIn(max = 720.dp).fillMaxWidth()
    // Like in any chat: the text field stays at the bottom, however long the answers get. Once there are entries to
    // check, their save bar belongs there and the field moves into the page.
    val docked = !fixing && s.drafts.isEmpty() && s.savedIds.isEmpty()
    val askInWords: @Composable () -> Unit = {
        GroupCard(width.padding(top = 8.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (fixing) Text(stringResource(R.string.smart_fix_still_wrong), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (fixing) Text(
                    stringResource(R.string.smart_fix_intro),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = s.text, onValueChange = vm::setText,
                    placeholder = { Text(stringResource(if (fixing) R.string.smart_fix_hint else if (s.chat.isNotEmpty()) R.string.smart_hint_chat else R.string.smart_hint)) },
                    minLines = if (!docked) 2 else if (s.chat.isEmpty()) 3 else 1,
                    maxLines = 6,
                    trailingIcon = { if (!s.working) VoiceButton { vm.setText(appendHeard(s.text, it)) } },
                    modifier = Modifier.fillMaxWidth().testTag("smart_input"),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (s.working) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(
                            s.thinkingOf?.let { stringResource(R.string.smart_thinking_of, it) } ?: stringResource(if (s.aiAvailable) R.string.smart_thinking else R.string.smart_reading),
                            Modifier.weight(1f).padding(start = 12.dp),
                        )
                        TextButton(onClick = vm::cancel) { Text(stringResource(R.string.action_cancel)) }
                    } else {
                        // Who answers, and the way to change it.
                        if (!fixing && !s.understood) Box(Modifier.weight(1f)) {
                            AssistChip(
                                onClick = { showModels = true },
                                label = { Text(stringResource(if (s.online) R.string.brain_online else s.model?.title() ?: if (s.aiAvailable) R.string.brain_own_file else R.string.brain_rules), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = { Text(if (s.online) "🌐" else if (s.aiAvailable) "✨" else "⚙️") },
                                trailingIcon = { Icon(Icons.Filled.KeyboardArrowDown, null) },
                                modifier = Modifier.testTag("chat_model"),
                            )
                        } else Text(
                            when {
                                !s.understood -> stringResource(if (s.aiAvailable) R.string.smart_ai_ready else R.string.smart_rules_only)
                                s.readBy != null -> stringResource(R.string.smart_read_by, stringResource(s.readBy!!.labelRes()))
                                else -> stringResource(R.string.smart_read_by_rules)
                            },
                            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = { vm.understand(names, sep) }, enabled = s.text.isNotBlank(), modifier = Modifier.testTag("smart_understand")) {
                            Text("✨ " + stringResource(if (fixing) R.string.smart_fix_apply else R.string.smart_understand))
                        }
                    }
                }
                if (!s.aiAvailable && !s.working) {
                    TextButton(onClick = onAiSettings, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                        Text(stringResource(R.string.smart_setup_ai))
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (fixing) R.string.smart_fix_title else R.string.smart_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                actions = {
                    if (!fixing) IconButton(onClick = { showHistory = true }, modifier = Modifier.testTag("chat_history")) { Icon(painterResource(R.drawable.ic_history), stringResource(R.string.history_title)) }
                    if (!fixing && s.chat.isNotEmpty()) TextButton(onClick = vm::newChat, modifier = Modifier.testTag("chat_new")) { Text(stringResource(R.string.chat_new)) }
                },
            )
        },
        bottomBar = {
            if (docked) androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(bottom = 8.dp), contentAlignment = Alignment.Center) { askInWords() }
            if (s.drafts.isNotEmpty() && s.savedIds.isEmpty()) {
                Surface(tonalElevation = 3.dp, modifier = Modifier.navigationBarsPadding().imePadding()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (questions > 0) pluralStringResource(R.plurals.smart_questions_left, questions, questions)
                            else stringResource(R.string.smart_all_answered),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (questions > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = { vm.checkTwins(sep); confirm = true }, enabled = questions == 0 && !s.working, modifier = Modifier.testTag("smart_save")) {
                            Text(pluralStringResource(R.plurals.smart_save, s.drafts.size, s.drafts.size))
                        }
                    }
                }
            }
        },
    ) { padding ->
        val list = androidx.compose.foundation.lazy.rememberLazyListState()
        // Keep the newest answer in view, right above the text field.
        LaunchedEffect(s.chat.lastOrNull()?.id) { if (s.chat.isNotEmpty()) list.animateScrollToItem(s.chat.size) }
        // The keyboard takes half the screen: keep the newest answer above it.
        LaunchedEffect(docked) {
            if (docked) androidx.compose.runtime.snapshotFlow { list.layoutInfo.viewportSize.height }.collect { if (vm.ui.value.chat.isNotEmpty()) list.scrollToItem(vm.ui.value.chat.size) }
        }
        // New entries were read: bring them up (they come after the chat and the text field).
        LaunchedEffect(s.drafts.firstOrNull()?.key) { if (!fixing && s.understood && s.drafts.isNotEmpty()) list.animateScrollToItem(s.chat.size + 2) }
        LazyColumn(
            state = list,
            modifier = Modifier.padding(padding).fillMaxSize().semantics { testTagsAsResourceId = true },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (s.savedIds.isNotEmpty()) item {
                HeroCard(width.padding(16.dp).testTag("smart_saved"), Tone.PRIMARY) {
                    Text("✅  " + pluralStringResource(R.plurals.smart_saved, s.savedIds.size, s.savedIds.size), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (!fixing) Text(
                        if (s.streak >= 2) pluralStringResource(R.plurals.chat_saved_streak, s.streak, s.streak) else stringResource(R.string.chat_saved_first),
                        Modifier.padding(top = 4.dp).testTag("smart_streak"), style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onBack) { Text(stringResource(R.string.action_done)) }
                        TextButton(onClick = vm::undo, modifier = Modifier.testTag("smart_undo")) { Text(stringResource(R.string.action_undo)) }
                    }
                    if (!fixing && !refs.reminderOn) TextButton(onClick = onReminder, modifier = Modifier.testTag("smart_reminder")) { Text("⏰ " + stringResource(R.string.reminder_offer)) }
                }
            }
            // Fixing starts from the message; the user's own words come after the entry, for what is still wrong.
            if (s.savedIds.isEmpty() && fixing) item { MessageCard(s, width.padding(top = 8.dp)) }
            if (!fixing) item {
                Column(width.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiDownloadCard(Modifier.padding(vertical = 6.dp))
                    if (!s.aiAvailable) UnlockAiCard(onAiSettings, Modifier.padding(vertical = 6.dp))
                }
            }
            if (s.savedIds.isEmpty() && !fixing) {
                s.openedFrom?.let { at ->
                    item(key = "opened") {
                        Text(
                            stringResource(R.string.history_from, historyTime(at)), width.padding(top = 12.dp), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
                items(s.chat, key = { "chat${it.id}" }) { turn ->
                    ChatBubbles(turn, names, last = turn == s.chat.last() && !s.working, onFill = vm::setText, onAsk = { vm.ask(it, names, sep) }, onDecide = vm::decide, onOpenTx = onOpenTx, onAiSettings = onAiSettings, modifier = width.animateItem())
                }
                if (docked && s.chat.isEmpty()) item {
                    Text(stringResource(R.string.smart_intro), width.padding(24.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!docked) item(key = "input") { askInWords() }
            }
            if (s.savedIds.isEmpty() && s.drafts.isNotEmpty()) item {
                LabeledDivider(
                    if (fixing) stringResource(R.string.smart_fix_entry) else pluralStringResource(R.plurals.smart_entries, s.drafts.size, s.drafts.size),
                    width.padding(top = 8.dp),
                )
            }
            if (s.savedIds.isEmpty()) items(s.drafts, key = { it.key }) { d ->
                DraftCard(d, refs, names, vm, sep, canRemove = !fixing, modifier = width.animateItem())
            }
            if (s.savedIds.isEmpty() && fixing) item { askInWords() }
            if (s.savedIds.isEmpty() && s.understood && !fixing) item {
                TextButton(onClick = vm::addBlank, modifier = width.padding(horizontal = 16.dp)) { Text("＋ " + stringResource(R.string.smart_add_blank)) }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showHistory) ChatHistorySheet(onOpen = { c -> showHistory = false; vm.openChat(c.id, c.updatedAt) }, onDeleted = vm::chatsDeleted, onDismiss = { showHistory = false })
    if (showModels) ModelSheet(onAiSettings = { showModels = false; onAiSettings() }, onDismiss = { showModels = false })
    if (confirm) {
        ConfirmDialog(s.drafts, s.twins, refs, names, vm, sep, onSave = { confirm = false; vm.save(sep, names) }, onDismiss = { confirm = false })
    }
}

/** The bank message(s) the entry was read from, word for word. */
@Composable
private fun MessageCard(s: SmartUi, modifier: Modifier) {
    GroupCard(modifier) {
        Column(Modifier.padding(16.dp).testTag("smart_message"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("📨  " + stringResource(R.string.smart_message_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (s.messages.isEmpty()) Text(
                stringResource(R.string.smart_message_missing), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            s.messages.forEach { m ->
                Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        if (!m.sender.isNullOrBlank()) Text(m.sender, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        androidx.compose.foundation.text.selection.SelectionContainer { Text(m.text, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
            if (s.readingMessage) Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.smart_reading), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodySmall)
            } else if (s.messages.isNotEmpty()) Text(
                s.messageReadBy?.let { stringResource(R.string.smart_message_read_ai, stringResource(it.labelRes())) } ?: stringResource(R.string.smart_message_read_rules),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun DraftCard(
    d: EntryDraft, refs: SmartRefs, names: Map<Long, String>, vm: SmartAddViewModel, sep: Char,
    canRemove: Boolean, modifier: Modifier,
) {
    var pickCategory by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    val currency = vm.currencyOf(d.accountId)
    val amountBad = d.amountText.isBlank() || (currency != null && vm.amountOf(d, sep) == null)
    val wanted = if (d.type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
    val cats = refs.categories.filter { it.type == wanted }
    val today = LocalToday.current

    AppCard(modifier.padding(horizontal = 16.dp, vertical = 6.dp).testTag("smart_draft")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                    listOf(TransactionType.EXPENSE, TransactionType.INCOME).forEachIndexed { i, t ->
                        SegmentedButton(
                            selected = d.type == t,
                            onClick = { vm.edit(d.key) { it.copy(type = t, categoryId = if (t == it.type) it.categoryId else null) } },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                        ) { Text(stringResource(if (t == TransactionType.EXPENSE) R.string.type_expense else R.string.type_income)) }
                    }
                }
                if (canRemove) IconButton(onClick = { vm.remove(d.key) }, modifier = Modifier.testTag("smart_remove")) {
                    Icon(Icons.Filled.Close, stringResource(R.string.action_delete))
                }
            }
            if (d.source.isNotBlank()) Text(
                "“${d.source}”", style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            OutlinedTextField(
                value = d.amountText,
                onValueChange = { v -> vm.edit(d.key) { it.copy(amountText = v.filter { c -> c.isDigit() || c == sep || c == '.' || c == ',' }) } },
                label = { Text(stringResource(R.string.smart_amount)) },
                suffix = currency?.let { { Text(it.code) } },
                isError = amountBad,
                supportingText = if (amountBad) { { Text(stringResource(R.string.smart_q_amount)) } } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().testTag("smart_amount"),
                textStyle = MaterialTheme.typography.titleMedium.copy(color = if (d.type == TransactionType.INCOME) incomeColor() else expenseColor()),
            )
            OutlinedTextField(
                value = d.merchant.orEmpty(), onValueChange = { v -> vm.edit(d.key) { it.copy(merchant = v) } },
                label = { Text(stringResource(R.string.smart_payee)) }, leadingIcon = { Text("🏪") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth().testTag("smart_merchant"),
            )

            Question(
                stringResource(if (d.categoryId == null) R.string.smart_q_category else if (d.categoryAssumed) R.string.smart_q_category_ai else R.string.smart_category),
                d.categoryId == null, soft = d.categoryAssumed,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val shown = (listOfNotNull(cats.firstOrNull { it.id == d.categoryId }) + cats.filter { it.parentId == null }.take(5)).distinctBy { it.id }
                shown.forEach { c ->
                    FilterChip(
                        selected = c.id == d.categoryId,
                        onClick = { vm.edit(d.key) { it.copy(categoryId = c.id, categoryAssumed = false) } },
                        label = { Text("${c.icon} ${names[c.id] ?: c.name}") },
                        modifier = Modifier.testTag("smart_cat_${c.id}"),
                    )
                }
                AssistChip(onClick = { pickCategory = true }, label = { Text(stringResource(R.string.smart_more)) }, modifier = Modifier.testTag("smart_cat_more"))
            }

            if (d.type == TransactionType.EXPENSE) {
                val whole = vm.amountOf(d, sep)
                var pickSplit by remember { mutableStateOf(false) }
                if (d.split != null) {
                    val works = vm.splitWorks(d, sep)
                    Question(stringResource(if (d.split.people.isEmpty()) R.string.split_q_who else if (!works) R.string.split_error else R.string.split_q_shared), !works)
                }
                FilterChip(
                    selected = d.split != null, onClick = { pickSplit = true }, enabled = whole != null,
                    label = { Text(splitLabel(whole, d.split), maxLines = 1, overflow = TextOverflow.Ellipsis) }, modifier = Modifier.testTag("smart_split"),
                )
                if (d.split != null && whole != null) splitText(whole, d.split)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (pickSplit && whole != null) {
                    val people by vm.people.collectAsStateWithLifecycle()
                    SplitSheet(whole, d.split, people, onDone = { sp -> vm.edit(d.key) { it.copy(split = sp) }; pickSplit = false }, onDismiss = { pickSplit = false })
                }
            }

            val accountQuestion = d.accountId == null || d.accountAssumed
            Question(
                when {
                    d.accountId == null -> stringResource(R.string.smart_q_account)
                    d.accountAssumed -> stringResource(R.string.smart_q_account_assumed)
                    else -> stringResource(R.string.smart_account)
                },
                d.accountId == null, soft = accountQuestion && d.accountId != null,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                refs.accounts.forEach { a ->
                    FilterChip(
                        selected = a.id == d.accountId,
                        onClick = { vm.edit(d.key) { it.copy(accountId = a.id, accountAssumed = false) } },
                        label = { Text("${a.icon} ${a.name}") },
                        modifier = Modifier.testTag("smart_acct_${a.id}"),
                    )
                }
            }

            Question(stringResource(if (d.dateAssumed) R.string.smart_q_date_assumed else R.string.smart_date), false, soft = d.dateAssumed)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(d.date == today, onClick = { vm.edit(d.key) { it.copy(date = today, dateAssumed = false) } }, label = { Text(stringResource(R.string.date_today)) })
                FilterChip(d.date == today.minusDays(1), onClick = { vm.edit(d.key) { it.copy(date = today.minusDays(1), dateAssumed = false) } }, label = { Text(stringResource(R.string.date_yesterday)) })
                val other = d.date != today && d.date != today.minusDays(1)
                FilterChip(other, onClick = { pickDate = true }, label = { Text(if (other) mediumDate(d.date) else "📅 " + stringResource(R.string.smart_pick_date)) })
            }

            OutlinedTextField(
                value = d.note.orEmpty(), onValueChange = { v -> vm.edit(d.key) { it.copy(note = v) } },
                label = { Text(stringResource(R.string.tx_note)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (pickCategory) {
        SearchablePickerDialog(
            title = stringResource(R.string.smart_category),
            items = cats,
            selected = cats.firstOrNull { it.id == d.categoryId },
            headline = { "${it.icon} ${names[it.id] ?: it.name}" },
            searchText = { names[it.id] ?: it.name },
            onPick = { c -> vm.edit(d.key) { it.copy(categoryId = c.id) }; pickCategory = false },
            onDismiss = { pickCategory = false },
        )
    }
    if (pickDate) {
        DatePickDialog(d.date, onPick = { date -> vm.edit(d.key) { it.copy(date = date, dateAssumed = false) }; pickDate = false }, onDismiss = { pickDate = false })
    }
}

/** A field label; a needed answer is shown as a highlighted question, an assumed value as a softer one. */
@Composable
private fun Question(text: String, needed: Boolean, soft: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (needed || soft) FontWeight.SemiBold else FontWeight.Normal,
            color = when {
                needed -> MaterialTheme.colorScheme.error
                soft -> MaterialTheme.colorScheme.tertiary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        if (needed) StatusPill(stringResource(R.string.smart_needed), Tone.ERROR)
        else if (soft) StatusPill(stringResource(R.string.smart_check), Tone.TERTIARY)
    }
}

@Composable
private fun ConfirmDialog(
    drafts: List<EntryDraft>, twins: Set<Long>, refs: SmartRefs, names: Map<Long, String>, vm: SmartAddViewModel, sep: Char,
    onSave: () -> Unit, onDismiss: () -> Unit,
) {
    val f = LocalFormatting.current.money
    AskDialog(
        onDismissRequest = onDismiss,
        emoji = "✅",
        title = { Text(pluralStringResource(R.plurals.smart_confirm_title, drafts.size, drafts.size)) },
        text = {
            Column(Modifier.semantics { testTagsAsResourceId = true }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.smart_confirm_body), style = MaterialTheme.typography.bodyMedium)
                LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(drafts, key = { it.key }) { d ->
                        val c = refs.categories.firstOrNull { it.id == d.categoryId }
                        val a = refs.accounts.firstOrNull { it.id == d.accountId }
                        val m = vm.amountOf(d, sep)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${c?.icon.orEmpty()} ${c?.let { names[it.id] ?: it.name }.orEmpty()}".trim(), fontWeight = FontWeight.Medium)
                                Text(
                                    listOfNotNull(mediumDate(d.date), a?.name, d.note?.ifBlank { null }).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                if (d.split != null && d.type == TransactionType.EXPENSE) Text(splitLabel(m, d.split), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                if (d.key in twins) Text(
                                    "⚠️ " + stringResource(R.string.smart_twin), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            if (m != null) Text(
                                (if (d.type == TransactionType.INCOME) "+" else "−") + f.format(m),
                                color = if (d.type == TransactionType.INCOME) incomeColor() else expenseColor(),
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onSave, modifier = Modifier.testTag("smart_confirm")) { Text(stringResource(R.string.smart_confirm_save)) } },
        dismissButton = { AskDismiss(onClick = onDismiss) { Text(stringResource(R.string.smart_confirm_back)) } },
    )
}

private fun AiProviderId.labelRes() = when (this) {
    AiProviderId.LOCAL -> R.string.ai_local
    AiProviderId.CLOUD -> R.string.ai_cloud
}
