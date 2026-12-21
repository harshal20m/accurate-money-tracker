package com.androidwalesir.accuratemoneytracker.ai

import com.androidwalesir.accuratemoneytracker.domain.MakeCommands
import com.androidwalesir.accuratemoneytracker.domain.SmallTalk
import com.androidwalesir.accuratemoneytracker.domain.ChatCommands
import com.androidwalesir.accuratemoneytracker.importer.AmountSign
import com.androidwalesir.accuratemoneytracker.importer.Amounts
import com.androidwalesir.accuratemoneytracker.importer.ColumnMapping
import com.androidwalesir.accuratemoneytracker.importer.DateParsing
import com.androidwalesir.accuratemoneytracker.importer.RawTable
import com.androidwalesir.accuratemoneytracker.importer.StatementParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale

/*
 * The AI engine's jobs, written for small on-device models: a short instruction, the data, and a fixed
 * JSON schema. Every answer is validated here and thrown away if anything is off (an index out of
 * range, an amount that isn't in the text, a category that doesn't exist). Pure Kotlin: unit-tested.
 */

/**
 * One request to a model. [schema] is a JSON Schema for the answer (for APIs with structured output);
 * [example] shows the same shape with placeholders, which small models follow far better than a schema.
 */
data class AiRequest(
    val system: String, val prompt: String, val schema: JsonObject, val maxTokens: Int = 400, val example: String = "",
    /** Conversation rather than extraction: let the model vary its wording. */
    val creative: Boolean = false,
    /**
     * Plain talk with a small model: [prompt] is the user's message as it is, [history] the turns before it.
     * No JSON, no instructions around the message.
     */
    val conversation: Boolean = false,
    val history: List<AiTasks.Exchange> = emptyList(),
    /** Second try after an answer that went in circles. */
    val noRepeat: Boolean = false,
)

/** A job: the request, and a validator that turns the model's JSON into a value (null = rejected). */
class AiTask<T>(
    val name: String, val request: AiRequest,
    /** For conversation: small models sometimes just answer instead of writing JSON. */
    val parseText: ((String) -> T?)? = null,
    val parse: (JsonObject) -> T?,
)

object AiJson {
    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    /** The first JSON object in a reply, ignoring code fences, "thinking" blocks and chatter around it. */
    fun extract(raw: String): JsonObject? {
        val text = raw.replace(Regex("(?s)<think>.*?</think>"), "").replace("```json", "").replace("```", "")
        val start = text.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until text.length) {
            val c = text[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> if (--depth == 0) return runCatching { json.parseToJsonElement(text.substring(start, i + 1)) as? JsonObject }.getOrNull()?.let(::unwrap)
            }
        }
        return null
    }

    /** Small models sometimes copy the schema's shape: {"type":"object","properties":{...answer...}}. */
    private fun unwrap(o: JsonObject): JsonObject {
        val inner = o["properties"] as? JsonObject ?: return o
        return if (o.keys.all { it == "type" || it == "properties" || it == "required" } && inner.values.none { it is JsonObject && "type" in it }) inner else o
    }

    fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }
        ?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", true) }

    fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.trim()?.toIntOrNull() }
    fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.let { it.booleanOrNull ?: it.contentOrNull?.toBooleanStrictOrNull() }

    // Schema helpers (JSON Schema subset every provider accepts).
    fun obj(required: List<String>, props: Map<String, JsonObject>): JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") { props.forEach { (k, v) -> put(k, v) } }
        putJsonArray("required") { required.forEach { add(JsonPrimitive(it)) } }
        put("additionalProperties", false)
    }
    fun type(vararg types: String): JsonObject = buildJsonObject {
        if (types.size == 1) put("type", types[0]) else put("type", buildJsonArray { types.forEach { add(JsonPrimitive(it)) } })
    }
    fun enumOf(values: List<String>, nullable: Boolean = false): JsonObject = buildJsonObject {
        put("type", if (nullable) buildJsonArray { add(JsonPrimitive("string")); add(JsonPrimitive("null")) } else JsonPrimitive("string"))
        put("enum", buildJsonArray { values.forEach { add(JsonPrimitive(it)) }; if (nullable) add(JsonNull) })
    }
    fun arrayOf(items: JsonObject): JsonObject = buildJsonObject { put("type", "array"); put("items", items) }
}

/** Text checks that keep a model from inventing numbers or names. */
object AiChecks {
    private fun digits(s: String) = s.filter { it.isDigit() }

    /** The amount's digits (without separators) occur in the text: "1,250.00" matches 1250 and 1250.00. */
    fun amountInText(amount: BigDecimal, text: String): Boolean {
        val plain = amount.abs().stripTrailingZeros().toPlainString()
        val intPart = plain.substringBefore('.')
        val runs = Regex("""\d[\d,.\s]*\d|\d""").findAll(text).map { digits(it.value) }.toList()
        val whole = digits(plain)
        return runs.any { r -> r == whole || r.startsWith(whole) && r.drop(whole.length).all { it == '0' } || r == intPart || r.startsWith(intPart) && r.length - intPart.length <= 2 && r.drop(intPart.length).all { it == '0' } }
    }

    /** Every number of two or more digits in [output] also appears in [facts]. */
    fun numbersFrom(output: String, facts: String): Boolean {
        val known = Regex("""\d[\d,.]*""").findAll(facts).map { digits(it.value) }.toSet()
        return Regex("""\d[\d,.]*""").findAll(output).map { digits(it.value) }.filter { it.length >= 2 }.all { n -> known.any { it == n || it.startsWith(n) } }
    }

    /** A name the model returned shares a real word with the source text (no invented merchants). */
    fun nameFromText(name: String, text: String): Boolean {
        val t = text.lowercase(Locale.ROOT)
        return name.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).any { it.length >= 3 && t.contains(it) }
    }

    private val currencySigns = mapOf("INR" to listOf("₹", "rs", "rs.", "inr", "rupee"), "USD" to listOf("$", "usd"), "EUR" to listOf("€", "eur"), "GBP" to listOf("£", "gbp"), "JPY" to listOf("¥", "jpy"))

    /** A currency the text actually shows (its code, or a common sign for it). */
    fun currencyInText(code: String, text: String): Boolean {
        val t = text.lowercase(Locale.ROOT)
        if (Regex("\\b${code.lowercase(Locale.ROOT)}\\b").containsMatchIn(t)) return true
        return currencySigns[code].orEmpty().any { s -> if (s.all(Char::isLetter) || s.endsWith(".")) Regex("(^|[^a-z])${Regex.escape(s)}([^a-z]|$)").containsMatchIn(t) else t.contains(s) }
    }

    fun pick(name: String?, options: List<String>): String? =
        name?.trim()?.let { n -> options.firstOrNull { it.equals(n, true) } ?: options.firstOrNull { o -> Regex("[^\\p{L}\\p{N}]").replace(o, "").equals(Regex("[^\\p{L}\\p{N}]").replace(n, ""), true) } }
}

object AiTasks {
    private const val SYSTEM = "You extract data for a personal finance app. Reply with one JSON object that matches the schema. No other text."

    // ---- Statement column mapping ----

    /**
     * Which column is the date, description, debit, credit, signed amount and balance, from the header and
     * three sample rows. The answer is accepted only if it reads at least one row of the statement.
     */
    fun columnMapping(table: RawTable, headerRow: Int, preferDayFirst: Boolean): AiTask<ColumnMapping> {
        val header = table.rows[headerRow]
        val samples = (headerRow + 1 until table.rows.size).filter { r -> table.rows[r].count { it.isNotBlank() } >= 2 }.take(3)
        val cols = header.indices.joinToString("\n") { c ->
            "$c: ${header[c].take(30)} | " + samples.joinToString(" ; ") { table.cell(it, c).take(30) }
        }
        val prompt = """Bank statement columns (index: header | sample values):
$cols

Give the column index for each field, or null if there is none.
date, description: required. debit = money out, credit = money in (two columns), or amount = one signed column. balance = running balance.
sign: NEGATIVE_IS_DEBIT if money out is negative in the amount column, POSITIVE_IS_DEBIT if money out is positive."""
        val n = header.size
        val idx = AiJson.type("integer", "null")
        val schema = AiJson.obj(
            listOf("date", "description", "debit", "credit", "amount", "balance", "sign"),
            mapOf(
                "date" to AiJson.type("integer"), "description" to AiJson.type("integer"),
                "debit" to idx, "credit" to idx, "amount" to idx, "balance" to idx,
                "sign" to AiJson.enumOf(AmountSign.entries.map { it.name }),
            ),
        )
        val example = """{"date": <index>, "description": <index>, "debit": <index or null>, "credit": <index or null>, "amount": <index or null>, "balance": <index or null>, "sign": "NEGATIVE_IS_DEBIT" or "POSITIVE_IS_DEBIT"}"""
        return AiTask("column_mapping", AiRequest(SYSTEM, prompt, schema, 120, example)) { o ->
            with(AiJson) {
                val date = o.int("date")?.takeIf { it in 0 until n } ?: return@AiTask null
                val desc = o.int("description")?.takeIf { it in 0 until n && it != date } ?: return@AiTask null
                fun opt(k: String) = o.int(k)?.takeIf { it in 0 until n }
                val amount = opt("amount")
                val debit = if (amount == null) opt("debit") else null
                val credit = if (amount == null) opt("credit") else null
                val balance = opt("balance")
                val used = listOfNotNull(date, desc, amount, debit, credit, balance)
                if (used.size != used.toSet().size) return@AiTask null
                val sign = runCatching { AmountSign.valueOf(o.str("sign") ?: "NEGATIVE_IS_DEBIT") }.getOrDefault(AmountSign.NEGATIVE_IS_DEBIT)
                val dataRows = (headerRow + 1 until table.rows.size).take(30)
                val m = ColumnMapping(
                    headerRow = headerRow, date = date, description = desc, debit = debit, credit = credit, amount = amount,
                    balance = balance, sign = sign,
                    dateFormat = DateParsing.detect(dataRows.map { table.cell(it, date) }, preferDayFirst),
                    decimalComma = Amounts.looksDecimalComma(dataRows.flatMap { r -> listOfNotNull(amount, debit, credit, balance).map { table.cell(r, it) } }),
                )
                m.takeIf { it.isUsable && it.dateFormat != null && StatementParser.parse(table, it, preferDayFirst).rows.isNotEmpty() }
            }
        }
    }

    // ---- Merchant clean-up and category ----

    data class MerchantGuess(val merchant: String?, val category: String?)

    /** Up to [CHUNK] statement descriptions → a short merchant name and one of [categories] each. */
    fun merchants(descriptions: List<String>, categories: List<String>): AiTask<Map<Int, MerchantGuess>> {
        require(descriptions.size <= CHUNK)
        val prompt = """Categories: ${categories.joinToString(", ")}

Bank transaction descriptions:
${descriptions.withIndex().joinToString("\n") { (i, d) -> "$i: ${d.take(120)}" }}

For each, give i, merchant (the shop or person name only, short, title case) and category (one from the list, or null)."""
        val schema = AiJson.obj(
            listOf("items"),
            mapOf("items" to AiJson.arrayOf(AiJson.obj(listOf("i", "merchant", "category"), mapOf(
                "i" to AiJson.type("integer"), "merchant" to AiJson.type("string", "null"), "category" to AiJson.enumOf(categories, nullable = true),
            )))),
        )
        val example = """{"items": [{"i": <number>, "merchant": "<shop or person>", "category": "<one category from the list>" or null}]}"""
        return AiTask("merchants", AiRequest(SYSTEM, prompt, schema, 60 + 40 * descriptions.size, example)) { o ->
            val items = (o["items"] as? JsonArray) ?: return@AiTask null
            val out = HashMap<Int, MerchantGuess>()
            for (e in items) {
                val item = e as? JsonObject ?: continue
                with(AiJson) {
                    val i = item.int("i")?.takeIf { it in descriptions.indices } ?: return@with
                    val merchant = item.str("merchant")?.take(40)?.takeIf { it.length >= 2 && AiChecks.nameFromText(it, descriptions[i]) }
                    val category = AiChecks.pick(item.str("category"), categories)
                    if (merchant != null || category != null) out[i] = MerchantGuess(merchant, category)
                }
            }
            out.takeIf { it.isNotEmpty() }
        }
    }

    const val CHUNK = 8

    // ---- Bank message fallback (on-device only) ----

    data class MessageGuess(val amount: BigDecimal, val currency: String?, val debit: Boolean, val merchant: String?, val last4: String?)

    /**
     * A bank SMS/notification the rules couldn't read. Optional(null) = the model says it isn't a completed
     * transaction; null = the answer was rejected.
     */
    fun message(text: String): AiTask<Optional<MessageGuess>> {
        val prompt = """Bank message:
"${text.take(400)}"

Is this a completed payment or deposit (not an OTP, offer, reminder or failed payment)?
If yes: amount (number as written), currency (ISO code or null), direction (debit = money out, credit = money in), merchant (or null), last4 (account or card digits, or null)."""
        val schema = AiJson.obj(
            listOf("isTransaction", "amount", "currency", "direction", "merchant", "last4"),
            mapOf(
                "isTransaction" to AiJson.type("boolean"), "amount" to AiJson.type("string", "null"),
                "currency" to AiJson.type("string", "null"), "direction" to AiJson.enumOf(listOf("debit", "credit"), nullable = true),
                "merchant" to AiJson.type("string", "null"), "last4" to AiJson.type("string", "null"),
            ),
        )
        val example = """{"isTransaction": true or false, "amount": "<number as written>" or null, "currency": "<ISO code>" or null, "direction": "debit" or "credit" or null, "merchant": "<name>" or null, "last4": "<4 digits>" or null}"""
        return AiTask("message", AiRequest(SYSTEM, prompt, schema, 120, example)) { o ->
            with(AiJson) {
                val isTx = o.bool("isTransaction") ?: return@AiTask null
                if (!isTx) return@AiTask Optional(null)
                val amount = o.str("amount")?.let { Amounts.parse(it) }?.abs()?.takeIf { it.signum() > 0 && AiChecks.amountInText(it, text) } ?: return@AiTask null
                val debit = when (o.str("direction")?.lowercase()) { "debit" -> true; "credit" -> false; else -> return@AiTask null }
                val currency = o.str("currency")?.uppercase(Locale.ROOT)?.takeIf { Regex("[A-Z]{3}").matches(it) && AiChecks.currencyInText(it, text) }
                val last4 = o.str("last4")?.filter(Char::isDigit)?.takeLast(4)?.takeIf { it.length == 4 && text.contains(it) }
                val merchant = o.str("merchant")?.take(40)?.takeIf { it.length >= 2 && text.contains(it, ignoreCase = true) }
                Optional(MessageGuess(amount, currency, debit, merchant, last4))
            }
        }
    }

    // ---- Quick entry fallback ----

    data class QuickGuess(val amount: BigDecimal?, val date: LocalDate?, val category: String?, val account: String?, val note: String?)

    /** "250 coffee yesterday card" when the rule-based parser missed the amount or category. */
    fun quickEntry(text: String, today: LocalDate, categories: List<String>, accounts: List<String>): AiTask<QuickGuess> {
        val prompt = """Today is $today (${today.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }}). Yesterday was ${today.minusDays(1)}.
Categories: ${categories.joinToString(", ")}
Accounts: ${accounts.joinToString(", ")}

Expense entry typed by the user: "${text.take(200)}"
Give amount (as written), date (yyyy-MM-dd, or null for today), category and account (from the lists, or null), and note (other words, or null)."""
        val schema = AiJson.obj(
            listOf("amount", "date", "category", "account", "note"),
            mapOf(
                "amount" to AiJson.type("string", "null"), "date" to AiJson.type("string", "null"),
                "category" to AiJson.enumOf(categories, nullable = true), "account" to AiJson.enumOf(accounts, nullable = true),
                "note" to AiJson.type("string", "null"),
            ),
        )
        val example = """{"amount": "<number>" or null, "date": "yyyy-MM-dd" or null, "category": "<from the list>" or null, "account": "<from the list>" or null, "note": "<other words>" or null}"""
        return AiTask("quick_entry", AiRequest(SYSTEM, prompt, schema, 120, example)) { o ->
            with(AiJson) {
                val amount = o.str("amount")?.let { Amounts.parse(it) }?.abs()?.takeIf { it.signum() > 0 && AiChecks.amountInText(it, text) }
                val date = o.str("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    ?.takeIf { !it.isBefore(today.minusDays(400)) && !it.isAfter(today.plusDays(31)) }
                val category = AiChecks.pick(o.str("category"), categories)
                val account = AiChecks.pick(o.str("account"), accounts)
                val note = o.str("note")?.take(100)?.takeIf { AiChecks.nameFromText(it, text) }
                if (amount == null && category == null && account == null) null else QuickGuess(amount, date, category, account, note)
            }
        }
    }

    // ---- Several entries described in words ----

    data class EntryGuess(
        val amount: BigDecimal,
        val income: Boolean,
        val date: LocalDate?,
        val category: String?,
        val account: String?,
        val note: String?, val merchant: String? = null)

    /**
     * "coffee 120, lunch 350 on card, got salary 50000" -> one entry per amount. Every amount must appear in
     * the text; categories and accounts must come from the lists; dates within the last 400 days.
     */
    fun dayEntries(text: String, today: LocalDate, categories: List<String>, accounts: List<String>): AiTask<List<EntryGuess>> {
        val prompt = """Today is $today (${today.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }}). Yesterday was ${today.minusDays(1)}.
Categories: ${categories.joinToString(", ")}
Accounts: ${accounts.joinToString(", ")}

The user described their spending and income in their own words:
"${text.take(1200)}"

List every separate payment or income in it, one item per amount. For each give: amount (number as written), type (expense or income), date (yyyy-MM-dd, or null if no day is mentioned), category and account (from the lists, or null if unsure), merchant (the shop or person paid or paying, or null), note (what it was for, a few words from the text, or null).
Do not invent entries or amounts that are not in the text."""
        val schema = AiJson.obj(
            listOf("items"),
            mapOf("items" to AiJson.arrayOf(AiJson.obj(listOf("amount", "type", "date", "category", "account", "merchant", "note"), mapOf(
                "amount" to AiJson.type("string"), "type" to AiJson.enumOf(listOf("expense", "income")),
                "date" to AiJson.type("string", "null"),
                "category" to AiJson.enumOf(categories, nullable = true), "account" to AiJson.enumOf(accounts, nullable = true),
                "merchant" to AiJson.type("string", "null"), "note" to AiJson.type("string", "null"),
            )))),
        )
        val example = """{"items": [{"amount": "<number>", "type": "expense" or "income", "date": "yyyy-MM-dd" or null, "category": "<from the list>" or null, "account": "<from the list>" or null, "merchant": "<shop or person>" or null, "note": "<few words>" or null}]}"""
        return AiTask("day_entries", AiRequest(SYSTEM, prompt, schema, 500, example)) { o ->
            val items = (o["items"] as? JsonArray) ?: return@AiTask null
            val out = mutableListOf<EntryGuess>()
            for (e in items.take(MAX_ENTRIES)) {
                val item = e as? JsonObject ?: continue
                with(AiJson) {
                    val amount = item.str("amount")?.let { Amounts.parse(it) }?.abs()
                        ?.takeIf { it.signum() > 0 && AiChecks.amountInText(it, text) } ?: return@with
                    val income = when (item.str("type")?.lowercase()) { "income" -> true; "expense" -> false; else -> return@with }
                    val date = item.str("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                        ?.takeIf { !it.isBefore(today.minusDays(400)) && !it.isAfter(today.plusDays(31)) }
                    val note = item.str("note")?.take(60)?.takeIf { AiChecks.nameFromText(it, text) }
                    val merchant = item.str("merchant")?.trim()?.take(40)?.takeIf { it.length >= 2 && AiChecks.nameFromText(it, text) }
                    out += EntryGuess(amount, income, date, AiChecks.pick(item.str("category"), categories), AiChecks.pick(item.str("account"), accounts), note, merchant)
                }
            }
            out.takeIf { it.isNotEmpty() }
        }
    }

    data class Correction(
        val amount: BigDecimal?,
        val income: Boolean?,
        val date: LocalDate?,
        val category: String?,
        val account: String?,
        val note: String?,
    )

    /**
     * The user says in words what's wrong with an entry ("it was a refund", "category is travel, 450 not 540").
     * Only fields the user changed come back; [current] holds the app's own values (type, amount, category,
     * account, date), never the bank message or the merchant read from it.
     */
    fun correction(current: String, text: String, today: LocalDate, categories: List<String>, accounts: List<String>): AiTask<Correction> {
        val prompt = """Today is $today. Categories: ${categories.joinToString(", ")}
Accounts: ${accounts.joinToString(", ")}

An entry in the app: $current
The user says what is wrong with it: "${text.take(300)}"

Give only what the user wants changed, null for everything else: amount (number as written by the user), type (expense or income), date (yyyy-MM-dd), category and account (from the lists), note."""
        val schema = AiJson.obj(
            listOf("amount", "type", "date", "category", "account", "note"),
            mapOf(
                "amount" to AiJson.type("string", "null"), "type" to AiJson.enumOf(listOf("expense", "income"), nullable = true),
                "date" to AiJson.type("string", "null"),
                "category" to AiJson.enumOf(categories, nullable = true), "account" to AiJson.enumOf(accounts, nullable = true),
                "note" to AiJson.type("string", "null"),
            ),
        )
        val example = """{"amount": "<number>" or null, "type": "expense" or "income" or null, "date": "yyyy-MM-dd" or null, "category": "<from the list>" or null, "account": "<from the list>" or null, "note": "<few words>" or null}"""
        return AiTask("correction", AiRequest(SYSTEM, prompt, schema, 120, example)) { o ->
            with(AiJson) {
                val amount = o.str("amount")?.let { Amounts.parse(it) }?.abs()?.takeIf { it.signum() > 0 && AiChecks.amountInText(it, text) }
                val income = when (o.str("type")?.lowercase()) { "income" -> true; "expense" -> false; else -> null }
                val date = o.str("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    ?.takeIf { !it.isBefore(today.minusDays(400)) && !it.isAfter(today.plusDays(31)) }
                val note = o.str("note")?.take(60)?.takeIf { AiChecks.nameFromText(it, text) }
                val c = Correction(amount, income, date, AiChecks.pick(o.str("category"), categories), AiChecks.pick(o.str("account"), accounts), note)
                c.takeIf { listOf(it.amount, it.income, it.date, it.category, it.account, it.note).any { v -> v != null } }
            }
        }
    }

    /** What the assistant wants to happen. Only [Say] shows the model's own words; the app does the rest. */
    sealed interface Answer {
        data class Say(val text: String) : Answer
        data class Do(val command: ChatCommands.Command) : Answer
        data class Total(val question: SmallTalk.Talk.HowMuch) : Answer
        data object Balance : Answer
        /** The message describes spending or income: read it as entries. */
        data object Add : Answer
        /** Sets something up; the details are read from the user's own words. */
        data class Make(val kind: MakeCommands.Kind, val about: String?) : Answer
    }

    /** One earlier exchange. [reply] is the assistant's own words, or a note without figures when the app answered. */
    data class Exchange(val said: String, val reply: String)

    private val ACTIONS = listOf("chat", "add", "total", "show", "balance", "delete", "change", "budget", "lend", "borrow", "settle", "repeat", "habit", "category", "project", "remind_on", "remind_off", "undo")
    private val PERIODS = mapOf(
        "today" to SmallTalk.Period.Today, "yesterday" to SmallTalk.Period.Yesterday, "this_week" to SmallTalk.Period.ThisWeek,
        "last_week" to SmallTalk.Period.LastWeek, "this_month" to SmallTalk.Period.ThisMonth, "last_month" to SmallTalk.Period.LastMonth,
    )

    /**
     * One turn of the conversation in "Tell AI". The model gets the user's words, the last few exchanges and the
     * category names, never balances, totals or entries. It either answers or names something for the app to do;
     * amounts must be in the user's text, and everything that changes data is confirmed by the user.
     */
    fun assistant(text: String, history: List<Exchange>, today: LocalDate, categories: List<String>, facts: List<String> = emptyList()): AiTask<Answer> {
        val system = "You are the friendly assistant inside a personal expense tracker app. Talk like a real person: answer what the user actually said, " +
            "in the user's language. Reply with one JSON object only."
        val before = if (history.isEmpty()) "" else "Conversation so far:\n" + history.joinToString("\n") { "User: ${it.said.take(200)}\nYou: ${it.reply.take(200)}" } + "\n\n"
        val prompt = """${before}New message from the user: "${text.take(600)}"

Today is $today. Categories: ${categories.joinToString(", ")}

Choose one action:
- chat: talk, questions, jokes, ideas, general tips. Write the answer in "reply": one to three short sentences. Do what was asked, build on the conversation, and never repeat an earlier reply. Don't turn every answer back to expenses.
- add: the user says they spent or received an amount.
- total: how much they spent or earned. Set period, and category if one is named.
- show: list their entries. Set period, and category if one is named.
- balance: how much money they have.
- delete: remove one entry. Set which: "last", or the words that describe it.
- change: correct one entry. Set which, and the new amount, category or date.
- budget: set a monthly budget. Set amount, and category if one is named.
- lend: they gave someone money that comes back. borrow: someone gave them money they must return. settle: such a loan was paid back. Set which to the person's name.
- repeat: add a payment or income that comes every week, month or year.
- habit, category, project: create a new one (a trip is a project). Set which to its name.
- remind_on (set time as HH:mm if given), remind_off: the daily reminder.
- undo: take back the last thing the app did.
${if (facts.isEmpty()) "You can't see their figures: never state any." else "These facts come from their own entries and are exact:\n" + facts.joinToString("\n") { "- $it" } + "\nAnswer questions about their money from these facts in \"reply\". Copy figures exactly and don't calculate new ones. If the facts don't cover it, say so."} Never say you saved, deleted or changed something. The app does that after asking.
Leave every other field null."""
        val known = (listOf(text) + facts).joinToString(" ")
        val nullable = AiJson.type("string", "null")
        val schema = AiJson.obj(
            listOf("action", "reply", "which", "amount", "category", "period", "date", "time", "income"),
            mapOf(
                "action" to AiJson.enumOf(ACTIONS), "reply" to nullable, "which" to nullable, "amount" to nullable,
                "category" to AiJson.enumOf(categories, nullable = true), "period" to AiJson.enumOf(PERIODS.keys.toList(), nullable = true),
                "date" to nullable, "time" to nullable, "income" to AiJson.type("boolean", "null"),
            ),
        )
        val example = """{"action": "chat", "reply": "<your answer>"}
For other actions, for example: {"action": "delete", "which": "last"} or {"action": "total", "period": "this_week", "category": null}"""
        return AiTask(
            "assistant", AiRequest(system, prompt, schema, 300, example, creative = true),
            parseText = { raw -> chatText(raw.replace(Regex("(?s)<think>.*?</think>"), ""), known)?.let(Answer::Say) },
        ) { o ->
            with(AiJson) {
                val amount = o.str("amount")?.let { Amounts.parse(it) }?.abs()?.takeIf { it.signum() > 0 && AiChecks.amountInText(it, text) }
                val category = AiChecks.pick(o.str("category"), categories)
                val period = PERIODS[o.str("period")?.lowercase()]
                val income = o.bool("income")
                val words = o.str("which")?.lowercase()?.split(Regex("[^\\p{L}]+"))?.filter { it.length >= 3 && it != "last" && it != "entry" && it != "expense" }.orEmpty()
                val which = ChatCommands.Which(words, income = income)
                when (o.str("action")?.lowercase()) {
                    "chat" -> o.str("reply")?.let { chatText(it, known) }?.let(Answer::Say)
                    "add" -> Answer.Add.takeIf { text.any(Char::isDigit) }
                    "total" -> Answer.Total(SmallTalk.Talk.HowMuch(period ?: SmallTalk.Period.ThisMonth, income == true, category))
                    "show" -> Answer.Do(ChatCommands.Command.Show(period, category, income, ChatCommands.MAX_SHOWN))
                    "balance" -> Answer.Balance
                    "delete" -> Answer.Do(ChatCommands.Command.Delete(which))
                    "change" -> {
                        val date = o.str("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.takeIf { !it.isBefore(today.minusDays(400)) && !it.isAfter(today) }
                        when {
                            amount != null -> Answer.Do(ChatCommands.Command.Change(which, amount = amount))
                            category != null -> Answer.Do(ChatCommands.Command.Change(which, category = category))
                            date != null -> Answer.Do(ChatCommands.Command.Change(which, date = date))
                            else -> null
                        }
                    }
                    "budget" -> amount?.let { Answer.Do(ChatCommands.Command.SetBudget(it, category)) } ?: Answer.Make(MakeCommands.Kind.BUDGET, category)
                    "lend", "borrow", "settle", "repeat", "habit", "category", "project" ->
                        Answer.Make(MakeCommands.Kind.valueOf(o.str("action")!!.uppercase()), o.str("which")?.trim()?.takeIf { w -> w.isNotEmpty() && text.contains(w, ignoreCase = true) })
                    "remind_on" -> Answer.Do(ChatCommands.Command.Reminder(true, o.str("time")?.let { runCatching { java.time.LocalTime.parse(it) }.getOrNull() }?.let { it.hour * 60 + it.minute }))
                    "remind_off" -> Answer.Do(ChatCommands.Command.Reminder(false, null))
                    "undo" -> Answer.Do(ChatCommands.Command.Undo)
                    // Small models sometimes leave the action out and only answer.
                    null -> o.str("reply")?.let { chatText(it, known) }?.let(Answer::Say)
                    else -> null
                }
            }
        }
    }

    /** The model's words, or null when they can't be shown: links, invented figures, or claims of having done something. */
    internal fun chatText(raw: String, said: String): String? {
        val t = raw.replace(Regex("[*_`#]+"), "").replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{2,}"), "\n").trim().trim('"')
        if (t.length !in 2..700 || '{' in t || NOT_IN_CHAT.containsMatchIn(t)) return null
        // An amount of money must be one the user mentioned.
        val figures = MONEY_FIGURE.findAll(t).mapNotNull { m -> m.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.replace(",", "")?.toBigDecimalOrNull() }
        return t.takeIf { figures.all { AiChecks.amountInText(it, said) } }
    }

    private val MONEY_FIGURE = Regex("(?i)(?:rs\\.?|inr|₹|\\$|€|£)\\s?(\\d[\\d,]*(?:\\.\\d+)?)|\\byou(?:'ve| have)? (?:spent|earned|saved|received|have)\\D{0,20}?(\\d[\\d,]*(?:\\.\\d+)?)")
    private val NOT_IN_CHAT = Regex(
        "(?i)https?:|www\\.|<[a-z/]|\\bi(?:'ve| have| just|'ll)?(?: just| now| already)? (?:saved|added|recorded|logged|deleted|removed|updated|set)\\b|" +
            "\\b(?:has|have) been (?:saved|added|recorded|logged|deleted|removed|updated|set)\\b|\\byou should (?:buy|sell|invest)\\b|" +
            "\\bi(?:'ll| will| can| am going to|'m going to)(?: \\w+)? (?:delete|remove|erase)\\b"
    )

    /** At most this many entries from one description. */
    const val MAX_ENTRIES = 30

    // ---- Monthly summary ----

    /**
     * A plain-language summary of [facts] (already formatted aggregates: totals, top categories, change
     * from last month). Rejected if it mentions a number that isn't in the facts.
     */
    fun monthlySummary(facts: String): AiTask<String> {
        val prompt = """Facts about the user's spending this month:
$facts

Write 2 or 3 short, friendly sentences summarising them. Use only these facts and numbers; give no advice about investments."""
        val schema = AiJson.obj(listOf("summary"), mapOf("summary" to AiJson.type("string")))
        return AiTask("summary", AiRequest(SYSTEM, prompt, schema, 200, """{"summary": "<2 or 3 sentences>"}""")) { o ->
            with(AiJson) {
                o.str("summary")?.replace(Regex("\\s+"), " ")?.takeIf { it.length in 20..600 && AiChecks.numbersFrom(it, facts) }
            }
        }
    }
}

/** A present value that may itself be null (so the engine can tell "no" from "rejected"). */
data class Optional<T>(val value: T?)
