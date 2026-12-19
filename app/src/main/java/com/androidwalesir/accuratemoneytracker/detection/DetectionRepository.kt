package com.androidwalesir.accuratemoneytracker.detection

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
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** Tells the user about a new detection; the real one posts a notification, tests use a fake. */
interface DetectionNotifier {
    suspend fun detected(d: DetectedTransactionEntity, quickAdd: Boolean)
    fun dismiss(id: Long)
}

/**
 * Turns bank messages into review items and review items into transactions. Everything happens on the
 * device; the message text is parsed and hashed, never stored. Nothing becomes a transaction until the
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
    fun observeOpen(): Flow<List<DetectedTransactionEntity>> = dao.observeOpen()
    fun observeOpenCount(): Flow<Int> = dao.observeOpenCount()
    fun observeHandled(): Flow<List<DetectedTransactionEntity>> = dao.observeHandled()
    suspend fun get(id: Long) = dao.get(id)

    /**
     * One incoming message. Returns the new item's id, or null when detection is off, the message was
     * seen before, or it isn't a completed transaction (OTP, promotion, failed payment, reminder…).
     */
    suspend fun ingest(text: String, sender: String?, source: TransactionSource, receivedAt: Long = clock.millis()): Long? {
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

        val duplicateOf = txDao.findSimilar(
            parsed.amount.minor, parsed.amount.currency.code, account?.id, receivedAt,
            receivedAt - DUPLICATE_WINDOW_MS, receivedAt + DUPLICATE_WINDOW_MS,
        )
        val twin = dao.similar(
            parsed.amount.minor, parsed.amount.currency.code, parsed.last4,
            receivedAt - DUPLICATE_WINDOW_MS, receivedAt + DUPLICATE_WINDOW_MS,
        ).isNotEmpty()

        val item = DetectedTransactionEntity(
            source = source, textHash = hash, sender = sender?.take(60), type = type,
            amountMinor = parsed.amount.minor, currency = parsed.amount.currency.code,
            last4 = parsed.last4, merchant = parsed.merchant, paymentMode = parsed.paymentMode,
            accountId = account?.id, toAccountId = if (type == TransactionType.TRANSFER) cash?.id else null,
            categoryId = category, projectId = project, confidence = parsed.confidence,
            status = if (duplicateOf != null || twin) DetectionStatus.DUPLICATE else DetectionStatus.PENDING,
            duplicateOfTxId = duplicateOf, receivedAt = receivedAt, zoneId = zone.id, localDate = day,
        )
        val id = dao.insert(item)
        if (id <= 0) return null
        // Possible duplicates wait quietly in the inbox instead of pinging the user.
        if (item.status == DetectionStatus.PENDING) notifier.detected(item.copy(id = id), canQuickAdd(item))
        return id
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

    /** Creates the transaction as detected. False when something is missing; then use Edit. */
    suspend fun accept(id: Long): Boolean {
        val d = dao.get(id) ?: return false
        if (d.status == DetectionStatus.ACCEPTED || !canQuickAdd(d)) return false
        val account = accounts.get(d.accountId!!) ?: return false
        val base = prefs.prefs.first().baseCurrency ?: CurrencyCode(account.currency)
        val zone = runCatching { ZoneId.of(d.zoneId) }.getOrDefault(ZoneId.systemDefault())
        val at = Instant.ofEpochMilli(d.receivedAt).atZone(zone)
        val input = TransactionInput(
            type = d.type, amount = Money(d.amountMinor, CurrencyCode(account.currency)),
            accountId = account.id, toAccountId = d.toAccountId, categoryId = d.categoryId,
            merchant = d.merchant, paymentMode = d.paymentMode,
            date = DayKey.toDate(d.localDate), time = at.toLocalTime(), source = d.source, projectId = d.projectId,
        )
        if (d.currency != account.currency) return false
        val built = TransactionBuilder.build(input, base, zone, ZonedDateTime.now(clock.withZone(zone)))
        if (built !is BuildResult.Ok) return false
        val txId = transactions.save(built.entity.copy(source = d.source))
        markAccepted(id, txId)
        return true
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

    suspend fun cleanUp() = dao.deleteHandledBefore(clock.millis() - KEEP_HANDLED_MS)

    // ---- matching ----

    /**
     * The account the message is about: by its last digits; otherwise the only bank/card account in
     * that currency. Null rather than a guess, so the user picks it.
     */
    internal fun matchAccount(active: List<AccountEntity>, last4: String?, currency: String): AccountEntity? {
        if (last4 != null) {
            val byDigits = active.filter { a ->
                val l = a.last4 ?: return@filter false
                l.length >= 3 && (l.endsWith(last4) || last4.endsWith(l))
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
        const val KEEP_HANDLED_MS = 30L * 24 * 60 * 60 * 1000
    }
}

/** Reads a bank message with an on-device model when the user allowed it (AI settings). */
interface MessageAi {
    suspend fun read(text: String): com.androidwalesir.accuratemoneytracker.ai.AiTasks.MessageGuess?
}
