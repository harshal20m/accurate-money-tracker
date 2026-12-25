package com.androidwalesir.accuratemoneytracker.detection

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.AppDatabase
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.DetectedTransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.DetectionStatus
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionSource
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.ProjectRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class DetectionRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private class FakeNotifier : DetectionNotifier {
        val posted = mutableListOf<Pair<DetectedTransactionEntity, Boolean>>()
        val updated = mutableListOf<Pair<DetectedTransactionEntity, Boolean>>()
        val dismissed = mutableListOf<Long>()
        override suspend fun detected(d: DetectedTransactionEntity, quickAdd: Boolean) { posted += d to quickAdd }
        override suspend fun updated(d: DetectedTransactionEntity, quickAdd: Boolean) { updated += d to quickAdd }
        override fun dismiss(id: Long) { dismissed += id }
    }

    private lateinit var db: AppDatabase
    private lateinit var scope: CoroutineScope
    private lateinit var prefs: UserPrefsRepository
    private lateinit var txRepo: TransactionRepository
    private lateinit var projects: ProjectRepository
    private lateinit var repo: DetectionRepository
    private val notifier = FakeNotifier()
    private val now = Instant.parse("2026-12-18T10:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val t = now.toEpochMilli()
    private var bank = 0L
    private var cash = 0L
    private var food = 0L

    private val swiggy = "Spent Rs.450.00 From HDFC Bank Card x1234 At SWIGGY On 2026-12-18:13:45:10 Not You? Call 18002586161"
    private val swiggyAgain = "Rs 450.00 debited from your card ending 1234 at SWIGGY. Avl bal Rs 9,000"

    @Before fun setUp() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val store = PreferenceDataStoreFactory.create(scope = scope) { tmp.newFile("p.preferences_pb").also { it.delete() } }
        prefs = UserPrefsRepository(store)
        prefs.completeOnboarding("IN", CurrencyCode("INR"))
        prefs.setDetectionEnabled(true)
        txRepo = TransactionRepository(db, db.transactionDao(), db.tagDao(), db.merchantRuleDao(), clock)
        projects = ProjectRepository(db.projectDao(), db.transactionDao(), clock)
        repo = DetectionRepository(
            db.detectionDao(), db.accountDao(), db.categoryDao(), db.transactionDao(), txRepo, projects, prefs, notifier, ai, clock,
        )
        bank = db.accountDao().insert(AccountEntity(name = "HDFC", type = AccountType.BANK, currency = "INR", last4 = "1234", color = 0, icon = "", createdAt = 0, updatedAt = 0))
        cash = db.accountDao().insert(AccountEntity(name = "Cash", type = AccountType.CASH, currency = "INR", color = 0, icon = "", createdAt = 0, updatedAt = 0))
        food = db.categoryDao().insert(CategoryEntity(name = "Food", icon = "", color = 0, type = CategoryType.EXPENSE))
    }

    /** Stands in for the on-device model; null = it couldn't read the message. */
    private val ai = object : MessageAi {
        var answer: com.androidwalesir.accuratemoneytracker.ai.AiTasks.MessageGuess? = null
        var calls = 0
        override suspend fun read(text: String) = answer.also { calls++ }
    }

    @After fun tearDown() {
        db.close()
        scope.cancel()
    }

    private fun today() = DayKey.of(t, ZoneId.systemDefault())

    /** A typed-in entry, which also teaches the merchant → category rule. */
    private suspend fun typedEntry(merchant: String?, at: Long, amount: Long = 45_000) = txRepo.save(
        TransactionEntity(
            type = TransactionType.EXPENSE, amountMinor = amount, currency = "INR", baseAmountMinor = amount,
            accountId = bank, categoryId = food, merchant = merchant, dateTime = at, zoneId = "UTC",
            localDate = DayKey.of(at, ZoneOffset.UTC), createdAt = at, updatedAt = at,
        )
    )

    @Test fun offOrNotFinancialGivesNothing() = runBlocking {
        prefs.setDetectionEnabled(false)
        assertNull(repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t))
        prefs.setDetectionEnabled(true)
        assertNull(repo.ingest("123456 is your OTP. Do not share.", "VM-HDFCBK", TransactionSource.NOTIFICATION, t))
        // SMS needs its own switch.
        assertNull(repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.SMS, t))
        assertTrue(notifier.posted.isEmpty())
    }

    @Test fun aKnownBrandCanBeAddedWithOneTap() = runBlocking {
        val delivery = db.categoryDao().insert(CategoryEntity(name = "food_delivery", nameResKey = "food_delivery", icon = "", color = 0, type = CategoryType.EXPENSE))
        val id = repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t)!!
        assertEquals(delivery, repo.get(id)!!.categoryId)
        assertTrue("quick add offered", notifier.posted.single().second)
    }

    @Test fun pendingItemMatchesAccountAndLearnedCategory() = runBlocking {
        typedEntry("Swiggy", t - 10 * 24 * 3600_000L, amount = 30_000)
        val id = repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t)!!
        val d = repo.get(id)!!
        assertEquals(DetectionStatus.PENDING, d.status)
        assertEquals(45_000L, d.amountMinor)
        assertEquals(bank, d.accountId)
        assertEquals(food, d.categoryId)
        assertEquals(today(), d.localDate)
        assertEquals(1, notifier.posted.size)
        assertTrue("quick add offered", notifier.posted.single().second)
        // The same message again (e.g. posted twice) is ignored.
        assertNull(repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t + 1000))
        assertEquals(1, repo.observeOpen().first().size)
    }

    @Test fun secondAlertForSamePaymentIsADuplicate() = runBlocking {
        repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t)!!
        val second = repo.ingest(swiggyAgain, "HDFC", TransactionSource.NOTIFICATION, t + 60_000)!!
        assertEquals(DetectionStatus.DUPLICATE, repo.get(second)!!.status)
        assertEquals("no ping for duplicates", 1, notifier.posted.size)
        assertEquals(2, repo.observeOpenCount().first())
    }

    @Test fun alreadyTypedInIsADuplicate() = runBlocking {
        val txId = typedEntry(null, t - 30 * 60_000L)
        val id = repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t)!!
        val d = repo.get(id)!!
        assertEquals(DetectionStatus.DUPLICATE, d.status)
        assertEquals(txId, d.duplicateOfTxId)
        // Outside the window it's a new payment.
        val later = repo.ingest(swiggyAgain, "HDFC", TransactionSource.NOTIFICATION, t + 3 * 3600_000L)!!
        assertEquals(DetectionStatus.PENDING, repo.get(later)!!.status)
    }

    @Test fun acceptCreatesTransactionWithSourceAndProject() = runBlocking {
        typedEntry("Swiggy", t - 10 * 24 * 3600_000L, amount = 30_000)
        val trip = projects.save(
            ProjectEntity(name = "Goa", type = ProjectType.TRIP, icon = "", color = 0, startDate = DayKey.of(LocalDate.of(2026, 12, 15)), endDate = DayKey.of(LocalDate.of(2026, 12, 25)), createdAt = 0, updatedAt = 0)
        )
        val id = repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t)!!
        assertEquals(trip, repo.get(id)!!.projectId)
        assertTrue(repo.accept(id) is AddResult.Added)
        val d = repo.get(id)!!
        assertEquals(DetectionStatus.ACCEPTED, d.status)
        val tx = db.transactionDao().get(d.transactionId!!)!!
        assertEquals(TransactionSource.NOTIFICATION, tx.source)
        assertEquals(45_000L, tx.amountMinor)
        assertEquals(bank, tx.accountId)
        assertEquals(food, tx.categoryId)
        assertEquals(trip, tx.projectId)
        assertEquals("Swiggy", tx.merchant)
        assertTrue(id in notifier.dismissed)
        assertEquals("not twice", AddResult.AlreadyAdded, repo.accept(id))
        assertEquals(0, repo.observeOpenCount().first())
    }

    @Test fun withoutCategoryAcceptNeedsTheSheet() = runBlocking {
        val id = repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t)!!
        assertNull(repo.get(id)!!.categoryId)
        assertFalse(notifier.posted.single().second)
        assertEquals(AddResult.NeedsEdit, repo.accept(id))
        // The add sheet saves it and links it.
        val txId = typedEntry("SWIGGY", t)
        repo.markAccepted(id, txId)
        assertEquals(txId, repo.get(id)!!.transactionId)
    }

    @Test fun sameMomentAlertsAreCheckedOneByOne() = runBlocking {
        // An SMS and the app's alert land together on different threads.
        listOf(swiggy to "VM-HDFCBK", swiggyAgain to "HDFC").map { (text, from) ->
            async(Dispatchers.IO) { repo.ingest(text, from, TransactionSource.NOTIFICATION, t) }
        }.awaitAll()
        val open = repo.observeOpen().first()
        assertEquals(setOf(DetectionStatus.PENDING, DetectionStatus.DUPLICATE), open.map { it.status }.toSet())
        assertEquals(1, notifier.posted.size)
    }

    @Test fun doubleTapOnAddSavesOnce() = runBlocking {
        typedEntry("Swiggy", t - 10 * 24 * 3600_000L, amount = 30_000)
        val id = repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t)!!
        val results = List(5) { async(Dispatchers.IO) { repo.accept(id) } }.awaitAll()
        assertEquals(1, results.count { it is AddResult.Added })
        assertEquals(1, db.transactionDao().observeDay(today()).first().size)
    }

    @Test fun typedInAfterTheMessageIsCaughtOnAdd() = runBlocking {
        typedEntry("Swiggy", t - 10 * 24 * 3600_000L, amount = 30_000)
        val id = repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t)!!
        typedEntry("Dinner", t + 5 * 3600_000L)
        assertEquals(AddResult.Duplicate, repo.accept(id))
        assertEquals(DetectionStatus.DUPLICATE, repo.get(id)!!.status)
        assertEquals(1, db.transactionDao().observeDay(today()).first().size)
        // Now labelled: tapping Add again means "yes, it really is another one".
        assertTrue(repo.accept(id) is AddResult.Added)
    }

    @Test fun entriesWithoutAClockTimeMatchByDay() = runBlocking {
        // Recurring rent was created at midnight; the bank writes eight hours later.
        val rent = typedEntry(null, t - 8 * 3600_000L)
        db.transactionDao().get(rent)!!.let { db.transactionDao().update(it.copy(source = TransactionSource.RECURRING)) }
        val id = repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t)!!
        assertEquals(rent, repo.get(id)!!.duplicateOfTxId)
        // Money in is never a duplicate of money out.
        val refund = repo.ingest("Rs 450.00 credited to your a/c XX1234 from SWIGGY REFUND. -HDFC Bank", "HDFC", TransactionSource.NOTIFICATION, t + 60_000)!!
        assertEquals(TransactionType.INCOME, repo.get(refund)!!.type)
        assertEquals(DetectionStatus.PENDING, repo.get(refund)!!.status)
    }

    private val gpay = "com.google.android.apps.nbu.paisa.user"
    private val phonepe = "com.phonepe.app"
    private val hdfcApp = "com.snapwork.hdfc"

    /** Feeds (text, sender) one minute apart; returns what waits in the inbox. */
    private suspend fun inboxAfter(vararg messages: Pair<String, String>): List<DetectedTransactionEntity> {
        messages.forEachIndexed { i, (text, from) -> repo.ingest(text, from, TransactionSource.NOTIFICATION, t + i * 60_000L) }
        return repo.observeOpen().first()
    }

    @Test fun oneDebitReportedBySmsAndAppsIsOneItem() = runBlocking {
        val open = inboxAfter(
            "Sent Rs.450.00 From HDFC Bank A/C x1234 To SWIGGY On 18/12/26 Ref 634512345678 Not You? Call 18002586161" to "VM-HDFCBK",
            "SWIGGY. You paid ₹450.00" to gpay,
            "HDFC Bank. Rs 450.00 debited from a/c XX234 towards UPI" to hdfcApp,
        )
        assertEquals(1, open.size)
        assertEquals(TransactionType.EXPENSE, open.single().type)
        assertEquals("one ping", 1, notifier.posted.size)
    }

    @Test fun oneCreditReportedBySmsAndAppsIsOneItem() = runBlocking {
        val open = inboxAfter(
            "Credit Alert! Rs.500.00 credited to HDFC Bank A/c xx1234 on 18-12-26 from VPA rahul@okaxis (UPI 634512345679)" to "VM-HDFCBK",
            "Rahul Sharma paid you ₹500.00" to gpay,
            "Payment of ₹500 received from Rahul Sharma" to phonepe,
        )
        assertEquals(1, open.size)
        assertEquals(TransactionType.INCOME, open.single().type)
        assertEquals("one ping", 1, notifier.posted.size)
    }

    @Test fun twoEqualPaymentsWithTwoAlertsEachStayTwo() = runBlocking {
        val open = inboxAfter(
            "Sent Rs.20.00 From HDFC Bank A/C x1234 To CHAI POINT On 18/12/26 Ref 634512345001" to "VM-HDFCBK",
            "CHAI POINT. You paid ₹20.00" to gpay,
            "Sent Rs.20.00 From HDFC Bank A/C x1234 To CHAI POINT On 18/12/26 Ref 634512345002" to "VM-HDFCBK",
            "CHAI POINT. You paid ₹20" to gpay,
        )
        assertEquals(2, open.size)
        assertTrue("different reference numbers: not even a possible duplicate", open.all { it.status == DetectionStatus.PENDING })
    }

    @Test fun lateAppAlertAfterAddOrIgnoreStaysQuiet() = runBlocking {
        typedEntry("Swiggy", t - 10 * 24 * 3600_000L, amount = 30_000)
        val first = repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t)!!
        assertTrue(repo.accept(first) is AddResult.Added)
        assertNull(repo.ingest("SWIGGY. You paid ₹450.00", gpay, TransactionSource.NOTIFICATION, t + 5 * 60_000L))
        assertEquals(0, repo.observeOpenCount().first())
        assertEquals(1, notifier.posted.size)
    }

    @Test fun appFirstThenSmsFillsInTheAccount() = runBlocking {
        db.accountDao().insert(AccountEntity(name = "SBI", type = AccountType.BANK, currency = "INR", last4 = "9876", color = 0, icon = "", createdAt = 0, updatedAt = 0))
        val id = repo.ingest("SWIGGY. You paid ₹450.00", gpay, TransactionSource.NOTIFICATION, t)!!
        assertNull(repo.get(id)!!.accountId)
        assertNull(repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t + 60_000L))
        val d = repo.get(id)!!
        assertEquals(bank, d.accountId)
        assertEquals("1234", d.last4)
        assertEquals(mapOf(id to 1), repo.observeMergedCounts().first())
        assertEquals("one payment, one notification", 1, notifier.posted.size)
        assertEquals("which now names the account", bank, notifier.updated.single().first.accountId)
        // Wrong guess? The user can take them apart again.
        repo.separate(id)
        assertEquals(2, repo.observeOpenCount().first())
    }

    @Test fun cardInOneMessageAndAccountInTheOtherIsLabelled() = runBlocking {
        inboxAfter(
            "Spent Rs.450.00 From HDFC Bank Card x5678 At SWIGGY On 2026-12-18:13:45:10" to "VM-HDFCBK",
            "HDFC Bank. Rs 450.00 debited from a/c XX1234" to hdfcApp,
        ).let { open ->
            assertEquals(setOf(DetectionStatus.PENDING, DetectionStatus.DUPLICATE), open.map { it.status }.toSet())
            assertEquals(1, notifier.posted.size)
        }
    }

    @Test fun messageTextIsKeptOnlyWhileItIsNeeded() = runBlocking {
        val id = repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t)!!
        repo.ingest("SWIGGY. You paid ₹450.00", gpay, TransactionSource.NOTIFICATION, t + 60_000L)
        assertEquals(listOf(swiggy, "SWIGGY. You paid ₹450.00"), repo.messagesOf(id).map { it.rawText })
        fun later(hours: Long) = DetectionRepository(
            db.detectionDao(), db.accountDao(), db.categoryDao(), db.transactionDao(), txRepo, projects, prefs, notifier, ai,
            Clock.fixed(now.plusSeconds(hours * 3600), ZoneOffset.UTC),
        )
        // Still waiting: both texts stay, however old.
        later(72).cleanUp()
        assertEquals(2, repo.messagesOf(id).size)
        repo.ignore(id)
        later(2).cleanUp()
        assertEquals("an hour later Undo still has it", 2, repo.messagesOf(id).size)
        later(25).cleanUp()
        assertEquals(0, repo.messagesOf(id).size)
    }

    @Test fun removingHandledItemsForgetsThemButNotThePayment() = runBlocking {
        typedEntry("Swiggy", t - 10 * 24 * 3600_000L, amount = 30_000)
        val id = repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t)!!
        val added = repo.accept(id) as AddResult.Added
        val undo = repo.forget(setOf(id))
        assertEquals(0, repo.observeHandled().first().size)
        repo.get(id)!!.let { assertNull(it.merchant); assertNull(it.rawText) }
        assertFalse("the transaction stays", db.transactionDao().get(added.transactionId)!!.isDeleted)
        // The same alert again, or the app's late one, doesn't bring it back.
        assertNull(repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t + 1000))
        assertNull(repo.ingest("SWIGGY. You paid ₹450.00", gpay, TransactionSource.NOTIFICATION, t + 60_000L))
        assertEquals(0, repo.observeOpenCount().first())
        undo()
        assertEquals("Swiggy", repo.observeHandled().first().single().merchant)
    }

    @Test fun differentBanksAreDifferentPayments() = runBlocking {
        val open = inboxAfter(
            "Sent Rs.500.00 From HDFC Bank A/C x1234 To RAVI On 18/12/26" to "VM-HDFCBK",
            "Dear UPI user A/C X9876 debited by 500.0 on date 18Dec26 trf to RAVI Refno 634512345009. -SBI" to "VM-SBIUPI",
        )
        assertEquals(2, open.size)
    }

    @Test fun ignoreAndUndo() = runBlocking {
        val id = repo.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t)!!
        repo.ignore(id)
        assertEquals(DetectionStatus.REJECTED, repo.get(id)!!.status)
        assertEquals(0, repo.observeOpenCount().first())
        assertEquals(1, repo.observeHandled().first().size)
        repo.reopen(id)
        assertEquals(DetectionStatus.PENDING, repo.get(id)!!.status)
    }

    @Test fun atmWithdrawalBecomesTransferToCash() = runBlocking {
        val id = repo.ingest(
            "Dear Customer, Rs.2000 withdrawn at SBI ATM S1NB000123 from A/cX1234 on 18Dec26 Transaction Number 1234. Available Balance Rs.10000.",
            "AX-ATMSBI", TransactionSource.NOTIFICATION, t,
        )!!
        val d = repo.get(id)!!
        assertEquals(TransactionType.TRANSFER, d.type)
        assertEquals(bank, d.accountId)
        assertEquals(cash, d.toAccountId)
        assertTrue(repo.accept(id) is AddResult.Added)
        val tx = db.transactionDao().get(repo.get(id)!!.transactionId!!)!!
        assertEquals(TransactionType.TRANSFER, tx.type)
        assertEquals(cash, tx.toAccountId)
    }

    @Test fun unknownAccountIsLeftEmpty() = runBlocking {
        db.accountDao().insert(AccountEntity(name = "Other", type = AccountType.BANK, currency = "INR", color = 0, icon = "", createdAt = 0, updatedAt = 0))
        val id = repo.ingest("Rs 300 debited from A/c XX9999 to VPA shop@upi. -ICICI", "ICICIB", TransactionSource.NOTIFICATION, t)!!
        assertNull("two INR bank accounts, digits don't match: no guess", repo.get(id)!!.accountId)
    }

    @Test fun cleanUpDropsOldHandledItems() = runBlocking {
        val old = DetectionRepository(
            db.detectionDao(), db.accountDao(), db.categoryDao(), db.transactionDao(), txRepo, projects, prefs, notifier, ai,
            Clock.fixed(now.minusSeconds(40L * 24 * 3600), ZoneOffset.UTC),
        )
        val id = old.ingest(swiggy, "VM-HDFCBK", TransactionSource.NOTIFICATION, t)!!
        old.ignore(id)
        val keep = repo.ingest(swiggyAgain, "HDFC", TransactionSource.NOTIFICATION, t + 5 * 3600_000L)!!
        repo.cleanUp()
        assertNull(repo.get(id))
        assertNotNull(repo.get(keep))
    }

    @Test fun aiReadsWhatTheRulesCouldNotFinish() = runBlocking {
        val text = "INR 640.00 Blue Tokai Coffee card XX1234 ref 99812"
        val rules = MessageParser.parse(text, "HDFCBK", CurrencyCode("INR"))
        assertTrue("rules miss the direction: $rules", rules is ParseResult.Skipped && rules.reason in setOf(SkipReason.NO_DIRECTION, SkipReason.NO_AMOUNT))
        assertNull("no AI answer: nothing stored", repo.ingest(text, "HDFCBK", TransactionSource.NOTIFICATION, t))
        ai.answer = com.androidwalesir.accuratemoneytracker.ai.AiTasks.MessageGuess(java.math.BigDecimal("640.00"), "INR", true, "Blue Tokai Coffee", "1234")
        val id = repo.ingest(text, "HDFCBK", TransactionSource.NOTIFICATION, t)!!
        val d = repo.get(id)!!
        assertEquals(64000L, d.amountMinor)
        assertEquals(bank, d.accountId)
        assertEquals(DetectionRepository.AI_CONFIDENCE, d.confidence)
        // OTPs never reach the AI.
        val before = ai.calls
        assertNull(repo.ingest("123456 is your OTP for Rs 640 at Blue Tokai. Do not share.", "HDFCBK", TransactionSource.NOTIFICATION, t))
        assertEquals(before, ai.calls)
    }
}
