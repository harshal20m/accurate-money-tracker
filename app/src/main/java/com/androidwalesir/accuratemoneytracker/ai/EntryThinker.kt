package com.androidwalesir.accuratemoneytracker.ai

import com.androidwalesir.accuratemoneytracker.ai.AiTasks.Exchange
import com.androidwalesir.accuratemoneytracker.importer.Amounts
import java.math.BigDecimal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * Reads "250 geyser repair, 200pani puri aur 60 sandwich" in steps, the way a person would: first which things there
 * are, then for each one what it is and where it belongs. Measured with the real 0.8B model: it finds every amount
 * (24 of 24), but picks only 9 of 24 categories when it has to do both at once. One thing at a time, saying first what
 * it is, it gets 25 of 30. The model's own "thinking" mode took 20 s per message and gave no answer.
 */
class EntryThinker(private val complete: suspend (AiRequest) -> String) {

    /** [name] is null when the model's words aren't in the text. */
    data class Item(val name: String?, val amount: BigDecimal, val yesterday: Boolean, val income: Boolean)

    /** A category to choose from: its built-in [key], if any, tells what belongs in it. */
    data class Option(val id: Long, val name: String, val key: String?)

    /** Every thing with an amount in [text]; null when the model gave nothing usable. */
    suspend fun split(text: String): List<Item>? {
        val raw = ask(AiRequest(SPLIT_SYSTEM, text.take(500).trim(), NO_SCHEMA, 320, conversation = true, history = SPLIT_EXAMPLES)) ?: return null
        val list = runCatching { Json.parseToJsonElement(raw.substring(raw.indexOf('['), raw.lastIndexOf(']') + 1)) as JsonArray }.getOrNull() ?: return null
        // As often as the text has the number, so nothing is doubled and two things at the same price stay two.
        val left = numbersIn(text).toMutableList()
        return list.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            with(AiJson) {
                val amount = o.str("amount")?.let(Amounts::parse)?.abs() ?: return@mapNotNull null
                val i = left.indexOfFirst { it.compareTo(amount) == 0 }.takeIf { it >= 0 } ?: return@mapNotNull null
                left.removeAt(i)
                Item(
                    o.str("name")?.trim()?.take(60)?.takeIf { AiChecks.nameFromText(it, text) && it.any(Char::isLetter) },
                    amount,
                    yesterday = o.str("when") == "yesterday" && YESTERDAY.containsMatchIn(text),
                    income = o.str("type") == "income" && INCOME.containsMatchIn(text),
                )
            }
        }.ifEmpty { null }
    }

    /** Where [name] belongs, or null when the model doesn't know either: then the user is asked. */
    suspend fun category(name: String, options: List<Option>): Option? {
        val usable = options.filter { it.key != "other_expense" }
        val named = usable.associateBy { it.key }
        val shots = SHOTS.mapNotNull { (thing, what, key) -> named[key]?.let { Exchange(thing, "$what -> ${it.name}") } } + Exchange("paan", "a chewing leaf -> Other")
        val system = "Say what the thing is, then which category it belongs to. People also use Hindi words.\nCategories:\n" +
            usable.joinToString("\n") { o -> o.name + (MEANING[o.key]?.let { ": $it" } ?: "") } + "\nOther: nothing else fits"
        val raw = ask(AiRequest(system, name.take(60), NO_SCHEMA, 32, conversation = true, history = shots)) ?: return null
        val answer = raw.lineSequence().first().substringAfterLast("->").trim().trimEnd('.')
        return AiChecks.pick(answer, usable.map { it.name })?.let { n -> usable.first { it.name == n } }
    }

    private suspend fun ask(r: AiRequest): String? = try {
        withTimeoutOrNull(TIMEOUT_MS) { complete(r) }?.trim()?.ifEmpty { null }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    companion object {
        private const val TIMEOUT_MS = 60_000L
        private val NO_SCHEMA = JsonObject(emptyMap())
        private val YESTERDAY = Regex("(?i)\\b(yesterday|kal)\\b")
        private val INCOME = Regex("(?i)\\b(got|received|earned|salary|income|refund\\w*|from|mile|mila|aayi|aaya|sold|cashback|bonus)\\b")

        internal fun numbersIn(text: String): List<BigDecimal> = Regex("\\d[\\d,]*(?:\\.\\d{1,2})?").findAll(text).mapNotNull { it.value.trimEnd(',').replace(",", "").toBigDecimalOrNull() }.toList()

        private const val SPLIT_SYSTEM = "You read what someone spent or received and list every item. People write short, mixed Hindi and English, with numbers before or " +
            "after the thing, sometimes stuck together. \"aur\" means and, \"ka\" and \"ki\" belong to the thing. One item per amount; never skip an amount. Reply with the JSON list only."

        private val SPLIT_EXAMPLES = listOf(
            Exchange("milk 40 and bread 35 yesterday", """[{"name":"milk","amount":40,"when":"yesterday"},{"name":"bread","amount":35,"when":"yesterday"}]"""),
            Exchange("90 vada pav aur 300 ka petrol", """[{"name":"vada pav","amount":90},{"name":"petrol","amount":300}]"""),
            Exchange("plumber 500, 150dettol aur chappal 400", """[{"name":"plumber","amount":500},{"name":"dettol","amount":150},{"name":"chappal","amount":400}]"""),
            Exchange("got 5000 from papa, paid 1200 doctor fees", """[{"name":"papa","amount":5000,"type":"income"},{"name":"doctor fees","amount":1200}]"""),
            Exchange("bike service 1800", """[{"name":"bike service","amount":1800}]"""),
        )

        /** What belongs in the built-in categories, by `nameResKey`. */
        private val MEANING = mapOf(
            "food" to "anything to eat or drink", "groceries" to "vegetables, milk, kitchen supplies", "restaurants" to "street food, snacks, meals outside", "coffee" to "tea, coffee",
            "food_delivery" to "food ordered online", "transport" to "getting around, vehicle, parking, toll", "fuel" to "petrol, diesel", "taxi" to "auto, cab", "public_transport" to "bus, train, metro",
            "shopping" to "things for the house and for yourself", "clothing" to "clothes, shoes", "electronics" to "gadgets", "bills" to "household costs, repairs, maid, plumber", "rent" to "house rent",
            "utilities" to "electricity, water, gas cylinder", "phone_internet" to "recharge, wifi", "subscriptions" to "netflix, apps", "health" to "medicine, doctor, gym, protection",
            "entertainment" to "movies, games, parties", "education" to "school, books, course", "travel" to "trips, hotel, flight", "gifts" to "presents, donations, celebrations",
            "personal_care" to "haircut, cosmetics, soap", "fees_charges" to "bank fees, fines", "emi_loans" to "loan payments", "insurance" to "insurance premium",
        )

        private val SHOTS = listOf(
            Triple("vada pav", "a street snack", "restaurants"), Triple("plumber", "someone who repairs the home", "bills"), Triple("dettol", "for wounds and cleaning", "health"),
            Triple("chappal", "footwear", "clothing"), Triple("bike service", "care of a vehicle", "transport"), Triple("shampoo", "for washing hair", "personal_care"),
            Triple("onion", "a vegetable", "groceries"), Triple("charger", "a gadget", "electronics"), Triple("temple donation", "giving money", "gifts"), Triple("gas cylinder", "cooking gas", "utilities"),
            Triple("cricket match ticket", "fun", "entertainment"), Triple("bucket", "a thing for the house", "shopping"), Triple("rickshaw", "a ride", "taxi"), Triple("exam fees", "studying", "education"),
        )
    }
}
