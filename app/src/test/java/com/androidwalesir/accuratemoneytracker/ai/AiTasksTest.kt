package com.androidwalesir.accuratemoneytracker.ai

import com.androidwalesir.accuratemoneytracker.importer.CsvReader
import com.androidwalesir.accuratemoneytracker.importer.ImportDedupe
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.math.BigDecimal
import java.time.LocalDate

/** Validation of model output: the engine must reject anything invented or malformed. */
class AiTasksTest {
    private fun obj(json: String) = AiJson.extract(json)!!

    @Test fun extractsJsonFromChattyReplies() {
        assertEquals("1", AiJson.extract("Sure! ```json\n{\"a\": 1}\n``` hope that helps")!!["a"].toString())
        assertNotNull(AiJson.extract("<think>maybe {\"x\":2}</think>{\"a\":\"b } {\"}"))
        assertEquals("\"b } {\"", AiJson.extract("<think>{\"wrong\":1}</think>{\"a\":\"b } {\"}")!!["a"].toString())
        // A small model copying the schema's shape still counts; a real schema doesn't.
        assertEquals("1", AiJson.extract("""{"type":"object","properties":{"a":1}}""")!!["a"].toString())
        assertNull(AiJson.extract("""{"type":"object","properties":{"a":{"type":"integer"}}}""")!!["a"])
        assertNull(AiJson.extract("no json here"))
        assertNull(AiJson.extract("{\"a\": 1"))
    }

    @Test fun messageAcceptsOnlyAmountsFromTheText() {
        val text = "Your a/c XX4321 is debited for Rs.1,250.00 at BLUE TOKAI COFFEE"
        val t = AiTasks.message(text)
        val ok = t.parse(obj("""{"isTransaction":true,"amount":"1,250.00","currency":"INR","direction":"debit","merchant":"BLUE TOKAI COFFEE","last4":"4321"}"""))!!.value!!
        assertEquals(0, ok.amount.compareTo(BigDecimal("1250")))
        assertTrue(ok.debit)
        assertEquals("4321", ok.last4)
        // Invented amount, bad direction: rejected.
        assertNull(t.parse(obj("""{"isTransaction":true,"amount":"1500","currency":"INR","direction":"debit","merchant":null,"last4":null}""")))
        assertNull(t.parse(obj("""{"isTransaction":true,"amount":"1250","currency":"INR","direction":"sideways","merchant":null,"last4":null}""")))
        // Digits and merchant not in the text are dropped, not trusted.
        val partial = t.parse(obj("""{"isTransaction":true,"amount":"1250","currency":"rupees","direction":"debit","merchant":"Starbucks","last4":"9999"}"""))!!.value!!
        assertNull(partial.last4)
        assertNull(partial.merchant)
        assertNull(partial.currency)
        // A currency the message doesn't show is dropped (the account's currency is used instead).
        assertNull(t.parse(obj("""{"isTransaction":true,"amount":"1250","currency":"USD","direction":"debit","merchant":null,"last4":null}"""))!!.value!!.currency)
        assertEquals("INR", t.parse(obj("""{"isTransaction":true,"amount":"1250","currency":"INR","direction":"debit","merchant":null,"last4":null}"""))!!.value!!.currency)
        // "Not a transaction" is a valid answer, different from a rejected one.
        assertNull(t.parse(obj("""{"isTransaction":false,"amount":null,"currency":null,"direction":null,"merchant":null,"last4":null}"""))!!.value)
    }

    @Test fun columnMappingMustReadTheStatement() {
        val table = CsvReader.read("Posted,Payee,Out,In,Bal\n2026-12-01,COSTCO,85.20,,914.80\n2026-12-02,EMPLOYER,,1500.00,2414.80")
        val t = AiTasks.columnMapping(table, 0, preferDayFirst = false)
        val m = t.parse(obj("""{"date":0,"description":1,"debit":2,"credit":3,"amount":null,"balance":4,"sign":"NEGATIVE_IS_DEBIT"}"""))!!
        assertEquals(2, m.debit)
        assertEquals("yyyy-MM-dd", m.dateFormat)
        assertNull("index out of range", t.parse(obj("""{"date":0,"description":9,"debit":2,"credit":3,"amount":null,"balance":null,"sign":"NEGATIVE_IS_DEBIT"}""")))
        assertNull("one column twice", t.parse(obj("""{"date":0,"description":1,"debit":2,"credit":2,"amount":null,"balance":null,"sign":"NEGATIVE_IS_DEBIT"}""")))
        assertNull("date column holds no dates", t.parse(obj("""{"date":1,"description":0,"debit":2,"credit":3,"amount":null,"balance":null,"sign":"NEGATIVE_IS_DEBIT"}""")))
        assertNull("no money column", t.parse(obj("""{"date":0,"description":1,"debit":null,"credit":null,"amount":null,"balance":4,"sign":"NEGATIVE_IS_DEBIT"}""")))
    }

    @Test fun merchantsKeepOnlyKnownCategoriesAndRealNames() {
        val cats = listOf("Food & dining", "Transport")
        val t = AiTasks.merchants(listOf("UPI/DR/634512345678/SWIGGY/YESB", "UBER TRIP"), cats)
        val r = t.parse(obj("""{"items":[{"i":0,"merchant":"Swiggy","category":"food & dining"},{"i":1,"merchant":"Lyft","category":"Travel"},{"i":7,"merchant":"X","category":"Transport"}]}"""))!!
        assertEquals(AiTasks.MerchantGuess("Swiggy", "Food & dining"), r[0])
        assertNull("invented merchant and unknown category", r[1])
        assertEquals(1, r.size)
        assertNull(t.parse(obj("""{"items":[]}""")))
    }

    @Test fun quickEntryChecksAmountsDatesAndLists() {
        val today = LocalDate.of(2026, 12, 19)
        val t = AiTasks.quickEntry("lunch 240 yesterday card", today, listOf("Food & dining"), listOf("Credit card"))
        val g = t.parse(obj("""{"amount":"240","date":"2026-12-18","category":"Food & dining","account":"Credit card","note":"lunch"}"""))!!
        assertEquals(0, g.amount!!.compareTo(BigDecimal(240)))
        assertEquals(today.minusDays(1), g.date)
        val bad = t.parse(obj("""{"amount":"2400","date":"1999-01-01","category":"Food & dining","account":"Wallet","note":"pizza party"}"""))!!
        assertNull(bad.amount)
        assertNull(bad.date)
        assertNull(bad.account)
        assertNull(bad.note)
    }

    @Test fun summaryMayUseOnlyNumbersFromTheFacts() {
        val facts = "Spent: ₹12,400\nIncome: ₹50,000\nChange in spending: +8%"
        val t = AiTasks.monthlySummary(facts)
        assertNotNull(t.parse(obj("""{"summary":"You spent ₹12,400 this month, 8% more than last month, against ₹50,000 of income."}""")))
        assertNull(t.parse(obj("""{"summary":"You spent ₹12,400 and could save ₹3,000 next month by cooking at home."}""")))
        assertNull(t.parse(obj("""{"summary":"Ok."}""")))
    }

    @Test fun dedupeMatchesEachExistingEntryOnce() {
        val d = LocalDate.of(2026, 12, 1)
        val existing = listOf(ImportDedupe.Existing(d, 45000, incoming = false))
        val rows = listOf(d.plusDays(1) to -45000L, d to -45000L, d to 45000L)
        assertEquals(setOf(1), ImportDedupe.duplicates(rows, existing))
        assertEquals(emptySet<Int>(), ImportDedupe.duplicates(listOf(d.plusDays(3) to -45000L), existing))
    }

    // ---- Engine and eval ----

    private class Fake(override val id: AiProviderId, override val onDevice: Boolean, val ready: Boolean = true, val reply: (AiRequest) -> String) : AiProvider {
        var calls = 0
        override suspend fun isReady() = ready
        override suspend fun complete(request: AiRequest): String { calls++; return reply(request) }
    }

    /** Correct answers for the eval prompts, the way a good model would write them. */
    private fun perfect(r: AiRequest): String = when {
        "BLUE TOKAI" in r.prompt -> """{"isTransaction":true,"amount":"1,250.00","currency":"INR","direction":"debit","merchant":"BLUE TOKAI COFFEE","last4":"4321"}"""
        "Salary of INR" in r.prompt -> """{"isTransaction":true,"amount":"85,000.00","currency":"INR","direction":"credit","merchant":"ACME CORP","last4":"9876"}"""
        "Bank message" in r.prompt -> """{"isTransaction":false,"amount":null,"currency":null,"direction":null,"merchant":null,"last4":null}"""
        "Bank statement columns" in r.prompt -> """{"date":0,"description":1,"debit":2,"credit":3,"amount":null,"balance":4,"sign":"NEGATIVE_IS_DEBIT"}"""
        "transaction descriptions" in r.prompt -> """{"items":[{"i":0,"merchant":"Swiggy","category":"Food & dining"},{"i":1,"merchant":"Uber","category":"Transport"},{"i":2,"merchant":"Acme Corp","category":"Salary"}]}"""
        "Expense entry" in r.prompt -> """Here you go: {"amount":"240","date":"2026-12-18","category":"Food & dining","account":"Credit card","note":"lunch with team"}"""
        else -> "{}"
    }

    @Test fun evalScoresProviders() = runBlocking {
        val good = Fake(AiProviderId.LOCAL, true, reply = ::perfect)
        val bad = Fake(AiProviderId.CLOUD, false) { "I'm not sure." }
        val engine = AiEngine(listOf(good, bad))
        val s = AiEval.score(engine, good)
        assertEquals(AiEval.cases.size, s.total)
        assertEquals(s.total, s.passed)
        assertEquals(0, AiEval.score(engine, bad).passed)
    }

    @Test fun engineTriesProvidersInOrderAndHonoursOnDeviceOnly() = runBlocking {
        val off = Fake(AiProviderId.LOCAL, true, ready = false, reply = ::perfect)
        val broken = Fake(AiProviderId.LOCAL, true) { throw IOException("model crashed") }
        val cloud = Fake(AiProviderId.CLOUD, false, reply = ::perfect)
        val engine = AiEngine(listOf(off, broken, cloud))
        val task = AiTasks.message("Salary of INR 85,000.00 credited to your account ending 9876 by ACME CORP.")
        assertEquals(AiProviderId.CLOUD, engine.run(task)!!.provider)
        assertEquals(0, off.calls)
        assertNull("bank messages never go to the cloud", engine.run(task, onDeviceOnly = true))
        assertEquals(1, cloud.calls)
    }
}
