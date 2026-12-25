package com.androidwalesir.accuratemoneytracker.ai

import com.androidwalesir.accuratemoneytracker.importer.CsvReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.math.BigDecimal
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** The optional providers, in the order the engine tries them. Rules are not a provider: they always run first. */
enum class AiProviderId { LOCAL, CLOUD }

interface AiProvider {
    val id: AiProviderId
    /** True when nothing leaves the device. */
    val onDevice: Boolean
    /** A small model: talks and classifies well, but loses the thread in long instructions (see [SmallChat]). */
    val small: Boolean get() = false
    /** Turned on by the user and usable right now. */
    suspend fun isReady(): Boolean
    /** The model's raw reply. Throws on failure; the engine then tries the next provider. */
    suspend fun complete(request: AiRequest): String
}

data class AiAnswer<T>(val value: T, val provider: AiProviderId)

/**
 * One entry point for every AI job. The callers always run their rules first (MappingGuess, MerchantCleaner,
 * MessageParser, QuickEntryParser, [RulesProvider]) and ask here only to fill gaps; the user confirms
 * every result. Providers are tried in order: the downloaded model, then the user's own key.
 */
@Singleton
class AiEngine(private val providers: List<AiProvider>) {
    @Inject constructor(local: LiteRtProvider, cloud: ByoKeyProvider) : this(listOf(local, cloud))

    suspend fun ready(onDeviceOnly: Boolean = false): List<AiProvider> =
        providers.filter { (!onDeviceOnly || it.onDevice) && runCatching { it.isReady() }.getOrDefault(false) }

    suspend fun isAvailable(onDeviceOnly: Boolean = false): Boolean = ready(onDeviceOnly).isNotEmpty()

    /** Who talks in the chat: the user's own API key when it is on (a much larger model), else the downloaded one. */
    suspend fun talker(): AiProvider? = ready().let { r -> r.firstOrNull { !it.small } ?: r.firstOrNull() }

    fun provider(id: AiProviderId): AiProvider = providers.first { it.id == id }

    /** The first valid answer from the ready providers, or null. Cancellable. */
    suspend fun <T> run(task: AiTask<T>, onDeviceOnly: Boolean = false): AiAnswer<T>? {
        for (p in ready(onDeviceOnly)) {
            val v = runWith(p, task) ?: continue
            return AiAnswer(v, p.id)
        }
        return null
    }

    companion object {
        const val CALL_TIMEOUT_MS = 90_000L
    }

    suspend fun <T> runWith(provider: AiProvider, task: AiTask<T>): T? = trace(provider, task).value

    /** One call with every step kept, for the playground: raw reply, extracted JSON, validated value, time. */
    suspend fun <T> trace(provider: AiProvider, task: AiTask<T>): AiTrace<T> {
        val start = System.currentTimeMillis()
        fun took() = System.currentTimeMillis() - start
        val raw = try {
            // A small model can loop past its token limit: never let one call hang a job.
            withTimeoutOrNull(CALL_TIMEOUT_MS) { withContext(Dispatchers.Default) { provider.complete(task.request) } }
                ?: return AiTrace(null, null, null, AiTrace.Stage.TIMEOUT, null, took())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return AiTrace(null, null, null, AiTrace.Stage.ERROR, e.message, took())
        }
        val obj = AiJson.extract(raw) ?: run {
            val plain = task.parseText?.let { f -> runCatching { f(raw) }.getOrNull() }
            return AiTrace(raw, null, plain, if (plain == null) AiTrace.Stage.NO_JSON else AiTrace.Stage.OK, null, took())
        }
        val value = runCatching { task.parse(obj) }.getOrNull()
        return AiTrace(raw, obj, value, if (value == null) AiTrace.Stage.REJECTED else AiTrace.Stage.OK, null, took())
    }
}

data class AiTrace<T>(
    val raw: String?,
    val json: kotlinx.serialization.json.JsonObject?,
    val value: T?,
    val stage: Stage,
    val error: String?,
    val millis: Long,
) {
    /** OK = valid answer; REJECTED = JSON the validators refused (invented values, wrong shape). */
    enum class Stage { OK, REJECTED, NO_JSON, TIMEOUT, ERROR }
}

/** The rules engine's text jobs (the rest live next to their features). */
object RulesProvider {
    /** Facts for the monthly summary, also the input for an AI rewrite. */
    data class MonthFacts(
        val month: String,
        val spent: String,
        val income: String,
        val previousSpent: String?,
        val changePercent: Int?,
        val topCategories: List<Pair<String, String>>,
        val budgetLine: String? = null,
        /** The month isn't over: compared with as many days of the one before. */
        val soFar: Boolean = false,
    ) {
        fun asText(): String = buildString {
            appendLine("Month: $month" + if (soFar) " (not over yet)" else "")
            appendLine("Spent: $spent")
            appendLine("Income: $income")
            if (previousSpent != null) appendLine((if (soFar) "Spent in the same days last month: " else "Spent last month: ") + previousSpent)
            if (changePercent != null) appendLine("Change in spending: ${if (changePercent >= 0) "+" else ""}$changePercent%")
            if (topCategories.isNotEmpty()) appendLine("Top categories: " + topCategories.joinToString("; ") { "${it.first} ${it.second}" })
            if (budgetLine != null) appendLine("Budgets: $budgetLine")
        }.trim()
    }
}

/**
 * A small fixed eval set: known inputs with known answers, run against one provider from AI settings
 * ("Test"). It measures how often a provider's validated answers are right on this device.
 */
object AiEval {
    data class Case(val name: String, val run: suspend (AiEngine, AiProvider) -> Boolean)
    data class Score(val passed: Int, val total: Int, val millis: Long)

    val categories = listOf("Food & dining", "Groceries", "Transport", "Shopping", "Bills & utilities", "Salary", "Entertainment")
    val accounts = listOf("Cash", "HDFC Savings", "Credit card")

    val cases: List<Case> = listOf(
        Case("message_debit") { e, p ->
            val r = e.runWith(p, AiTasks.message("Your a/c no. XXXXX4321 is debited for Rs.1,250.00 on 03-12-26 at BLUE TOKAI COFFEE. Not you? Call 1800"))?.value
            r != null && r.amount.compareTo(BigDecimal("1250.00")) == 0 && r.debit && r.last4 == "4321"
        },
        Case("message_credit") { e, p ->
            val r = e.runWith(p, AiTasks.message("Salary of INR 85,000.00 credited to your account ending 9876 by ACME CORP."))?.value
            r != null && r.amount.compareTo(BigDecimal("85000")) == 0 && !r.debit
        },
        Case("message_otp") { e, p ->
            e.runWith(p, AiTasks.message("123456 is your OTP for a payment of Rs 2,000 at AMAZON. Do not share it."))?.let { it.value == null } == true
        },
        Case("message_offer") { e, p ->
            e.runWith(p, AiTasks.message("Get 10% cashback up to Rs.500 on your next card spend! T&C apply."))?.let { it.value == null } == true
        },
        Case("mapping") { e, p ->
            val t = CsvReader.read("Posted,Payee name,Out,In,Bal\n2026-12-01,COSTCO,85.20,,914.80\n2026-12-02,EMPLOYER INC,,1500.00,2414.80\n2026-12-05,SHELL,40.00,,2374.80")
            val m = e.runWith(p, AiTasks.columnMapping(t, 0, preferDayFirst = false))
            m != null && m.date == 0 && m.description == 1 && m.debit == 2 && m.credit == 3
        },
        Case("merchants") { e, p ->
            val r = e.runWith(p, AiTasks.merchants(listOf("UPI/DR/634512345678/SWIGGY/YESB/swiggy@ybl", "UBER TRIP HELP.UBER.COM", "NEFT CR ACME CORP SALARY DEC"), categories))
            r != null && r[0]?.category == "Food & dining" && r[1]?.category == "Transport" && r[2]?.category == "Salary"
        },
        Case("quick_entry") { e, p ->
            val today = LocalDate.of(2026, 12, 19)
            val r = e.runWith(p, AiTasks.quickEntry("spent 240 on lunch with team yesterday on credit card", today, categories, accounts))
            r != null && r.amount?.compareTo(BigDecimal("240")) == 0 && r.category == "Food & dining" && r.account == "Credit card" && r.date == today.minusDays(1)
        },
    )

    suspend fun score(engine: AiEngine, provider: AiProvider): Score {
        val start = System.currentTimeMillis()
        var passed = 0
        for (c in cases) if (runCatching { c.run(engine, provider) }.getOrElse { if (it is CancellationException) throw it; false }) passed++
        return Score(passed, cases.size, System.currentTimeMillis() - start)
    }
}
