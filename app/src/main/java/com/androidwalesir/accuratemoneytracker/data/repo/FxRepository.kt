package com.androidwalesir.accuratemoneytracker.data.repo

import java.time.LocalDate
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.RateDao
import com.androidwalesir.accuratemoneytracker.data.db.entity.ExchangeRateEntity
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.domain.FxRates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Optional ECB reference rates. Only fetched when the user turns them on; the app works fully without
 * them. Nothing about the user is sent: it's a plain GET of a public file.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class FxRepository @Inject constructor(
    private val dao: RateDao,
    private val prefs: UserPrefsRepository,
) {
    /** The newest cached rates, or null when rates are off or none were fetched yet. */
    val latest: Flow<FxRates?> = prefs.prefs.map { it.fxOnlineEnabled }.flatMapLatest { on ->
        if (!on) flowOf(null) else dao.observeLatest(ECB_BASE).map(::toRates)
    }

    suspend fun latestNow(): FxRates? = toRates(dao.latest(ECB_BASE))

    /** Downloads and caches the newest ECB rates. Throws IOException when neither source has them. */
    suspend fun refresh(): FxRates = withContext(Dispatchers.IO) {
        val rates = try {
            FxRates.parseFrankfurter(fetch(FxRates.FRANKFURTER_URL)) ?: throw IOException("Unexpected answer")
        } catch (e: IOException) {
            val direct = runCatching { FxRates.parseEcb(fetch(FxRates.ECB_URL)) }.getOrNull()
            direct ?: throw e
        }
        val day = DayKey.of(rates.date)
        dao.insertAll(rates.rates.map { (code, r) -> ExchangeRateEntity(ECB_BASE, code, day, r.toPlainString(), "ECB") })
        dao.prune(ECB_BASE, DayKey.of(rates.date.minusDays(30)))
        rates
    }

    /**
     * The rates of past days, oldest first, starting with the last working day before [from]. Whole days for all
     * currencies: the service doesn't learn which one is meant.
     */
    suspend fun history(from: LocalDate, to: LocalDate): List<FxRates> = withContext(Dispatchers.IO) {
        FxRates.parseHistory(fetch(FxRates.historyUrl(from.minusDays(7), to))) ?: throw IOException("Unexpected answer")
    }

    /** Replaced in tests. */
    internal var fetch: (String) -> String = ::get

    private fun get(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 15_000; readTimeout = 15_000 }
        try {
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode} from ${conn.url.host}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun toRates(list: List<ExchangeRateEntity>): FxRates? {
        if (list.isEmpty()) return null
        return FxRates(ECB_BASE, DayKey.toDate(list.first().date), list.associate { it.quote to BigDecimal(it.rate) })
    }

    companion object {
        const val ECB_BASE = "EUR"
    }
}
