package com.androidwalesir.accuratemoneytracker.detection

import kotlinx.coroutines.flow.map
import com.androidwalesir.accuratemoneytracker.importer.Amounts
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.AccountDao
import com.androidwalesir.accuratemoneytracker.data.db.dao.CategoryDao
import com.androidwalesir.accuratemoneytracker.data.db.dao.DetectionDao
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionDao
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.DetectedTransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.DetectionStatus
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionSource
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.ProjectRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.domain.BuildResult
import com.androidwalesir.accuratemoneytracker.domain.TransactionBuilder
import com.androidwalesir.accuratemoneytracker.domain.TransactionInput
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** What happened to a tapped Add. */
sealed interface AddResult {
    data class Added(val transactionId: Long) : AddResult
    /** A matching entry turned up since the message arrived; the item is now labelled and can still be added. */
    data object Duplicate : AddResult
    /** Already added earlier (a double tap, or the notification and the inbox). */
    data object AlreadyAdded : AddResult
    /** The account or category is missing: open the add sheet. */
    data object NeedsEdit : AddResult
}

/** Tells the user about a new detection; the real one posts a notification, tests use a fake. */
interface DetectionNotifier {
    suspend fun detected(d: DetectedTransactionEntity, quickAdd: Boolean)
    /** Another message told more about [d]: rewrites its notification without a sound, unless the user has cleared it. */
    suspend fun updated(d: DetectedTransactionEntity, quickAdd: Boolean)
    fun dismiss(id: Long)
}

/**
 * Turns bank messages into review items and review items into transactions. Everything happens on the
 * device; the message text is kept only while its item waits for the user (see [cleanUp]). Nothing becomes a transaction until the
 * user taps Add (here, in the inbox or on the notification) or saves it from the add sheet.
 */
@Singleton
class DetectionRepository @Inject constructor(
    private val dao: DetectionDao,
    private val accounts: AccountDao,
    private val categories: CategoryDao,
    private val txDao: TransactionDao,
    private val transactions: TransactionRepository,
    private val projects: ProjectRepository,
    private val prefs: UserPrefsRepository,
    private val notifier: DetectionNotifier,
    private val messageAi: MessageAi,
    private val clock: Clock,
) {
    /** One message and one Add at a time, so two alerts for a payment can't both pass the duplicate check. */
    private val lock = Mutex()

    fun observeOpen(): Flow<List<DetectedTransactionEntity>> = dao.observeOpen()
    fun observeOpenCount(): Flow<Int> = dao.observeOpenCount()
    fun observeHandled(): Flow<List<DetectedTransactionEntity>> = dao.observeHandled()
    suspend fun get(id: Long) = dao.get(id)

    /**
     * One incoming message. Returns the new item's id, or null when detection is off, the message was
     * seen before, it reports a payment another message already did (it joins that item), or it isn't a
     * completed transaction (OTP, promotion, failed payment, reminder…).
     */
    suspend fun ingest(text: String, sender: String?, source: TransactionSource, receivedAt: Long = clock.millis()): Long? = lock.withLock { ingestLocked(text, sender, source, receivedAt) }

    private suspend fun ingestLocked(text: String, sender: String?, source: TransactionSource, receivedAt: Long): Long? {
        val p = prefs.prefs.first()
        if (!p.detectionEnabled || !p.onboardingDone) return null
        if (source == TransactionSource.SMS && !p.smsEnabled) return null
        val hash = MessageParser.hash(text)
        if (dao.hashExists(hash)) return null
        val active = accounts.observeActive().first()

        // Parse once to learn the account, then again with its currency for messages without one.
        val result = MessageParser.parse(text, sender, p.baseCurrency)
        var parsed = (result as? ParseResult.Transaction)?.parsed
            ?: aiFallback(text, result, p.baseCurrency)
            ?: return null
        val account = matchAccount(active, parsed.last4, parsed.amount.currency.code)
        if (result is ParseResult.Transaction && account != null && account.currency != parsed.amount.currency.code) {
            (MessageParser.parse(text, sender, CurrencyCode(account.currency)) as? ParseResult.Transaction)?.parsed
                ?.takeIf { it.amount.currency.code == account.currency }?.let { parsed = it }
        }

        val zone = ZoneId.systemDefault()
        val day = DayKey.of(receivedAt, zone)
        // An ATM withdrawal moves money into the cash wallet; without one it stays an expense.
        val cash = if (parsed.atmWithdrawal) active.firstOrNull { it.type == AccountType.CASH && it.currency == parsed.amount.currency.code } else null
        val type = if (cash != null && account != null) TransactionType.TRANSFER else parsed.type
        val category = if (type == TransactionType.TRANSFER) null else suggestCategory(parsed.merchant, type)
        val project = if (type == TransactionType.EXPENSE) projects.activeOn(DayKey.toDate(day))?.id else null

        val duplicateOf = findSimilar(parsed.amount, type == TransactionType.INCOME, account?.id, receivedAt, day, selfId = 0)

        var item = DetectedTransactionEntity(
            source = source, textHash = hash, sender = sender?.take(60), type = type,
            amountMinor = parsed.amount.minor, currency = parsed.amount.currency.code,
            last4 = parsed.last4, merchant = parsed.merchant, paymentMode = parsed.paymentMode,
            accountId = account?.id, toAccountId = if (type == TransactionType.TRANSFER) cash?.id else null,
            categoryId = category, projectId = project, confidence = parsed.confidence,
            status = if (duplicateOf != null) DetectionStatus.DUPLICATE else DetectionStatus.PENDING,
            duplicateOfTxId = duplicateOf, receivedAt = receivedAt, zoneId = zone.id, localDate = day, refNo = parsed.refNo,
            rawText = text.take(MAX_TEXT),
        )
        val near = dao.near(item.amountMinor, item.currency, type == TransactionType.INCOME, receivedAt - REF_WINDOW_MS, receivedAt + REF_WINDOW_MS)
        val reports = if (near.isEmpty()) emptyMap() else dao.mergedInto(near.map { it.id }).groupBy { it.mergedInto }
        when (val match = SamePayment.find(item, near, reports)) {
            is SamePayment.Match.Same -> {
                merge(item, match.item)
                return null
            }
            SamePayment.Match.Maybe -> item = item.copy(status = DetectionStatus.DUPLICATE)
            SamePayment.Match.None -> Unit
        }
        val id = dao.insert(item)
        if (id <= 0) return null
        // Possible duplicates wait quietly in the inbox instead of pinging the user.
        if (item.status == DetectionStatus.PENDING) notifier.detected(item.copy(id = id), canQuickAdd(item))
        return id
    }

    /** Keeps [message] (for its hash) as one more report of [item], and fills in what [item] didn't know yet. */
    private suspend fun merge(message: DetectedTransactionEntity, item: DetectedTransactionEntity) {
        dao.insert(message.copy(status = DetectionStatus.MERGED, mergedInto = item.id, duplicateOfTxId = null, handledAt = clock.millis()))
        if (item.status != DetectionStatus.PENDING && item.status != DetectionStatus.DUPLICATE) return
        val fuller = item.copy(
            last4 = item.last4 ?: message.last4, merchant = item.merchant ?: message.merchant,
            paymentMode = item.paymentMode ?: message.paymentMode, accountId = item.accountId ?: message.accountId,
            categoryId = item.categoryId ?: message.categoryId.takeIf { item.type == message.type },
            refNo = item.refNo ?: message.refNo, confidence = maxOf(item.confidence, message.confidence),
        )
        if (fuller == item) return
        dao.update(fuller)
        if (fuller.status == DetectionStatus.PENDING) notifier.updated(fuller, canQuickAdd(fuller))
    }

    /** The user says the merged messages were other payments after all: each becomes an item again. */
    suspend fun separate(id: Long) = dao.separate(id)

    fun observeMergedCounts(): Flow<Map<Long, Int>> = dao.observeMergedCounts().map { l -> l.associate { it.id to it.count } }

    private suspend fun findSimilar(amount: Money, incoming: Boolean, accountId: Long?, at: Long, day: Int, selfId: Long): Long? {
        val date = DayKey.toDate(day)
        return txDao.findSimilar(
            amount.minor, amount.currency.code, incoming, accountId, at, at - DUPLICATE_WINDOW_MS, at + DUPLICATE_WINDOW_MS,
            day, DayKey.of(date.minusDays(1)), DayKey.of(date.plusDays(1)), DayKey.of(date.plusDays(2)), selfId,
        )
    }

    /**
     * The on-device AI's reading of a message that looked financial but that the rules couldn't finish
     * (no amount or no direction). OTPs, promotions, failed and non-financial texts never get here.
     * Low confidence, so it always waits in the inbox for the user.
     */
    private suspend fun aiFallback(text: String, result: ParseResult, base: CurrencyCode?): ParsedMessage? {
        val reason = (result as? ParseResult.Skipped)?.reason ?: return null
        if (reason != SkipReason.NO_AMOUNT && reason != SkipReason.NO_DIRECTION) return null
        val guess = messageAi.read(text) ?: return null
        val currency = guess.currency?.let { runCatching { CurrencyCode(it) }.getOrNull() } ?: base ?: return null
        val minor = runCatching { Amounts.toMinor(guess.amount, currency.minorUnits) }.getOrNull()?.takeIf { it > 0 } ?: return null
        return ParsedMessage(
            type = if (guess.debit) TransactionType.EXPENSE else TransactionType.INCOME,
            amount = Money(minor, currency), last4 = guess.last4, merchant = guess.merchant,
            paymentMode = null, atmWithdrawal = false, bankId = null, confidence = AI_CONFIDENCE,
        )
    }

    /** Add without opening the app: needs a recognised account and, for income/expense, a category. */
    fun canQuickAdd(d: DetectedTransactionEntity): Boolean =
        d.accountId != null && (d.type == TransactionType.TRANSFER && d.toAccountId != null || d.categoryId != null)

    /**
     * Creates the transaction as detected. A pending item is checked for duplicates once more, because the
     * user may have typed the payment in (or imported it) since; an item already labelled as a possible
     * duplicate is added as asked.
     */
    suspend fun accept(id: Long): AddResult = lock.withLock { acceptLocked(id) }

    private suspend fun acceptLocked(id: Long): AddResult {
        val d = dao.get(id) ?: return AddResult.NeedsEdit
        if (d.status == DetectionStatus.ACCEPTED) return AddResult.AlreadyAdded
        if (!canQuickAdd(d)) return AddResult.NeedsEdit
        if (d.status == DetectionStatus.PENDING) {
            findSimilar(Money(d.amountMinor, CurrencyCode(d.currency)), d.type == TransactionType.INCOME, d.accountId, d.receivedAt, d.localDate, d.id)?.let {
                dao.markDuplicate(id, it)
                notifier.dismiss(id)
                return AddResult.Duplicate
            }
        }
        val account = accounts.get(d.accountId!!) ?: return AddResult.NeedsEdit
        val base = prefs.prefs.first().baseCurrency ?: CurrencyCode(account.currency)
        val zone = runCatching { ZoneId.of(d.zoneId) }.getOrDefault(ZoneId.systemDefault())
        val at = Instant.ofEpochMilli(d.receivedAt).atZone(zone)
        val input = TransactionInput(
            type = d.type, amount = Money(d.amountMinor, CurrencyCode(account.currency)),
            accountId = account.id, toAccountId = d.toAccountId, categoryId = d.categoryId,
            merchant = d.merchant, paymentMode = d.paymentMode,
            date = DayKey.toDate(d.localDate), time = at.toLocalTime(), source = d.source, projectId = d.projectId,
        )
        if (d.currency != account.currency) return AddResult.NeedsEdit
        val built = TransactionBuilder.build(input, base, zone, ZonedDateTime.now(clock.withZone(zone)))
        if (built !is BuildResult.Ok) return AddResult.NeedsEdit
        val txId = transactions.save(built.entity.copy(source = d.source))
        markAccepted(id, txId)
        return AddResult.Added(txId)
    }

    /** The user saved it from the add sheet (possibly after editing). */
    suspend fun markAccepted(id: Long, transactionId: Long) {
        dao.setStatus(id, DetectionStatus.ACCEPTED, transactionId, clock.millis())
        notifier.dismiss(id)
    }

    suspend fun ignore(id: Long) {
        dao.setStatus(id, DetectionStatus.REJECTED, null, clock.millis())
        notifier.dismiss(id)
    }

    /** Undo an Ignore: back to the inbox. */
    suspend fun reopen(id: Long) = dao.setStatus(id, DetectionStatus.PENDING, null, null)

    /** Daily: drops old handled items, and the message texts of those handled over a day ago. */
    suspend fun cleanUp() {
        dao.deleteHandledBefore(clock.millis() - KEEP_HANDLED_MS)
        dao.wipeTexts(clock.millis() - KEEP_TEXT_MS)
    }

    /** Every message about this payment, the first one first. */
    suspend fun messagesOf(id: Long): List<DetectedTransactionEntity> =
        (listOfNotNull(dao.get(id)) + dao.mergedInto(listOf(id))).filter { !it.rawText.isNullOrBlank() }

    /**
     * The user removed handled items from the list ([ids] null = all of them). What the messages said is
     * wiped; the amount, time and hash stay (hidden) until the normal clean-up, so a repeated alert
     * doesn't bring the payment back. The transaction itself isn't touched. Returns the undo.
     */
    suspend fun forget(ids: Set<Long>? = null): suspend () -> Unit {
        val items = dao.handled().filter { ids == null || it.id in ids }
        val all = items + dao.mergedInto(items.map { it.id })
        all.forEach {
            dao.update(
                it.copy(
                    status = if (it.status == DetectionStatus.MERGED) it.status else DetectionStatus.REMOVED,
                    merchant = null, rawText = null, last4 = null, accountId = null, toAccountId = null, categoryId = null, projectId = null,
                ),
            )
        }
        return { all.forEach { dao.update(it) } }
    }

    // ---- matching ----

    /**
     * The account the message is about: by its last digits; otherwise the only bank/card account in
     * that currency. Null rather than a guess, so the user picks it.
     */
    internal fun matchAccount(active: List<AccountEntity>, last4: String?, currency: String): AccountEntity? {
        if (last4 != null) {
            val byDigits = active.filter { a ->
                val l = a.last4 ?: return@filter false
                l.length >= 3 && SamePayment.sameDigits(l, last4)
            }
            byDigits.firstOrNull { it.currency == currency }?.let { return it }
            byDigits.singleOrNull()?.let { return it }
        }
        return active.filter { it.currency == currency && it.type != AccountType.CASH }.singleOrNull()
    }

    private suspend fun suggestCategory(merchant: String?, type: TransactionType): Long? {
        val id = merchant?.let { transactions.suggestCategory(it) } ?: return null
        val c = categories.get(id) ?: return null
        val want = if (type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
        return id.takeIf { c.type == want && !c.isArchived }
    }

    companion object {
        /** Confidence of an on-device AI reading (rules score 50–90). */
        const val AI_CONFIDENCE = 40
        /** An SMS and an app alert for one payment, or an entry typed in right after paying. */
        const val DUPLICATE_WINDOW_MS = 2 * 60 * 60 * 1000L
        /** Messages with the same reference number are about one payment even when one comes a day late. */
        const val REF_WINDOW_MS = 48 * 60 * 60 * 1000L
        const val KEEP_TEXT_MS = 24L * 60 * 60 * 1000
        const val MAX_TEXT = 1_000
        const val KEEP_HANDLED_MS = 30L * 24 * 60 * 60 * 1000
    }
}

/** Reads a bank message with an on-device model when the user allowed it (AI settings). */
interface MessageAi {
    suspend fun read(text: String): com.androidwalesir.accuratemoneytracker.ai.AiTasks.MessageGuess?
}
