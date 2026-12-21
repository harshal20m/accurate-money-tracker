package com.androidwalesir.accuratemoneytracker.data.db

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.FxFiller
import com.androidwalesir.accuratemoneytracker.data.repo.FxRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class FxFillerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    private val prefs = UserPrefsRepository(PreferenceDataStoreFactory.create { File(context.cacheDir, "fx${System.nanoTime()}.preferences_pb") })
    private val clock = Clock.fixed(Instant.parse("2026-12-21T10:00:00Z"), ZoneOffset.UTC)
    private val asked = mutableListOf<String>()
    private val fx = FxRepository(db.rateDao(), prefs).apply {
        fetch = { url ->
            asked += url
            when {
                url.endsWith("/latest") -> """{"base":"EUR","date":"2026-12-18","rates":{"INR":100,"USD":1.25}}"""
                ".." in url -> """{"base":"EUR","rates":{"2026-12-04":{"INR":90,"USD":1},"2026-12-07":{"INR":95,"USD":1}}}"""
                else -> throw IOException("HTTP 503")
            }
        }
    }
    private val filler = FxFiller(db.transactionDao(), fx, prefs, clock)

    @After fun tearDown() = db.close()

    private suspend fun account(c: String) = db.accountDao().insert(AccountEntity(name = c, type = AccountType.CASH, currency = c, color = 0, icon = "", createdAt = 0, updatedAt = 0))
    private suspend fun entry(account: Long, currency: String, day: Int, rate: String? = null, base: Long? = null) = db.transactionDao().insert(
        TransactionEntity(type = TransactionType.EXPENSE, amountMinor = 10_00, currency = currency, accountId = account, fxRate = rate, baseAmountMinor = base, dateTime = 0, zoneId = "UTC", localDate = day, createdAt = 0, updatedAt = 0),
    )
    private suspend fun value(id: Long) = db.transactionDao().get(id)!!.baseAmountMinor

    /** The free service hangs now and then: what arrived is kept, the rest comes with the next try. */
    @Test fun aHiccupLosesNothing() = runBlocking {
        prefs.setBaseCurrency(CurrencyCode("INR")); prefs.setFxOnline(true)
        val usd = account("USD")
        val new = entry(usd, "USD", 20261221); val old = entry(usd, "USD", 20261207)
        val works = fx.fetch
        fx.fetch = { if (".." in it) throw IOException("timeout") else works(it) }
        assertTrue(runCatching { filler.fill() }.exceptionOrNull() is IOException)
        assertEquals(800_00L, value(new)); assertNull(value(old))
        fx.fetch = works
        assertEquals(1, filler.fill())
        assertEquals(950_00L, value(old))
    }

    @Test fun everyEntryGetsTheRateOfItsDay() = runBlocking {
        prefs.setBaseCurrency(CurrencyCode("INR"))
        val usd = account("USD"); val aed = account("AED")
        val today = entry(usd, "USD", 20261221)
        val sunday = entry(usd, "USD", 20261206) // no rates on a weekend: Friday's
        val monday = entry(usd, "USD", 20261207)
        val typed = entry(usd, "USD", 20261207, rate = "70", base = 700_00)
        val unknown = entry(aed, "AED", 20261221)

        assertEquals("off by default", 0, filler.fill())
        assertNull(value(today)); assertTrue(asked.isEmpty())

        prefs.setFxOnline(true)
        assertEquals(3, filler.fill())
        assertEquals(800_00L, value(today))
        assertEquals("80", db.transactionDao().get(today)!!.fxRate)
        assertEquals(900_00L, value(sunday))
        assertEquals(950_00L, value(monday))
        assertEquals("what the user typed stays", 700_00L, value(typed))
        assertNull("not among the official rates", value(unknown))
        // The service must not learn which currency it is about.
        assertTrue(asked.none { "USD" in it || "INR" in it })

        asked.clear()
        assertEquals(0, filler.fill())
        assertTrue("nothing new, nothing asked", asked.isEmpty())
    }
}
