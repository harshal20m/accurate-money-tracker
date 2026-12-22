package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.data.db.entity.Frequency
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitRuleType
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Things the user can set up in "Tell AI" beside entries: loans and paying them back, budgets, recurring payments,
 * habits, categories and projects. English and Hinglish. Like [ChatCommands] it only reads the words, and every name,
 * amount and date comes from them; the user confirms before anything is saved.
 *
 * [read] recognises clear wordings. For the rest a model says which [Kind] is meant, and [readAs] fills it in.
 */
object MakeCommands {
    enum class Kind { LEND, BORROW, SETTLE, BUDGET, REPEAT, HABIT, CATEGORY, PROJECT, ACCOUNT, REMOVE, GOAL, GOAL_MONEY }
    /** What [Remove] takes away. */
    enum class Thing { LOAN, HABIT, BUDGET }
    enum class Need { AMOUNT, PERSON, NAME }

    sealed interface Make
    /** [moved]: money changed hands; "Raj owes me 300" is only a debt, so no account changes. */
    data class Loan(val person: String?, val lent: Boolean, val amount: BigDecimal?, val due: LocalDate? = null, val note: String? = null, val moved: Boolean = true) : Make
    /** Null [amount] = everything. */
    data class Settle(val person: String?, val amount: BigDecimal?) : Make
    data class Budget(val amount: BigDecimal?, val topic: String?, val weekly: Boolean = false) : Make
    /** [remind]: only a reminder, the user pays it themselves. */
    data class Repeat(val name: String?, val amount: BigDecimal?, val income: Boolean, val frequency: Frequency, val first: LocalDate, val remind: Boolean = false) : Make
    /** [topic] is what [rule] is about, if it names a category; otherwise the habit is ticked off by hand. */
    data class Habit(val name: String?, val rule: HabitRuleType, val amount: BigDecimal? = null, val topic: String? = null, val weekly: Boolean = false) : Make
    data class Category(val names: List<String>, val income: Boolean, val under: String? = null) : Make
    data class Project(val name: String?, val trip: Boolean, val budget: BigDecimal? = null) : Make
    /** A new account; [amount] is what's in it now. */
    data class Account(val name: String?, val amount: BigDecimal?, val type: com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType) : Make
    /** Taking a loan (by person), a habit (by name) or a budget (by category, null = the overall one) away. */
    data class Remove(val thing: Thing, val name: String?, val weekly: Boolean = false) : Make
    /** Something to save up for; [deadline] is "by june" and the like. */
    data class Goal(val name: String?, val amount: BigDecimal?, val deadline: LocalDate? = null) : Make
    /** Money put aside for a goal, or taken out ([out]); a null [name] is fine when there's only one goal. */
    data class GoalMoney(val name: String?, val amount: BigDecimal?, val out: Boolean = false) : Make
    /** More than one loan in a message: they are done one at a time, instead of guessing who gets what. */
    data object OneAtATime : Make

    /** What has to be asked before it can be saved. */
    fun need(m: Make): Need? = when (m) {
        is Loan -> if (m.person == null) Need.PERSON else if (m.amount == null) Need.AMOUNT else null
        is Settle -> Need.PERSON.takeIf { m.person == null }
        is Budget -> Need.AMOUNT.takeIf { m.amount == null }
        is Repeat -> if (m.name == null) Need.NAME else if (m.amount == null) Need.AMOUNT else null
        is Habit -> if (m.name == null) Need.NAME else if (m.rule == HabitRuleType.MAX_PER_PERIOD && m.amount == null) Need.AMOUNT else null
        is Category -> Need.NAME.takeIf { m.names.isEmpty() }
        is Project -> Need.NAME.takeIf { m.name == null }
        is Account -> Need.NAME.takeIf { m.name == null }
        is Goal -> if (m.name == null) Need.NAME else if (m.amount == null) Need.AMOUNT else null
        is GoalMoney -> Need.AMOUNT.takeIf { m.amount == null }
        is Remove -> when (m.thing) { Thing.LOAN -> Need.PERSON; Thing.HABIT -> Need.NAME; Thing.BUDGET -> null }.takeIf { m.name == null }
        OneAtATime -> null
    }

    /** The answer to that question, or null when [text] is about something else. */
    fun fill(m: Make, text: String, today: LocalDate): Make? {
        val s = text.trim().trimEnd('.', '!')
        if (s.isEmpty() || '?' in s) return null
        val amount = amounts(s.lowercase()).singleOrNull()
        val short = s.takeIf { it.split(Regex("\\s+")).size <= 5 && !QUESTION.containsMatchIn(it.lowercase()) }
        return when (need(m)) {
            Need.AMOUNT -> if (amount == null) null else when (m) {
                is Loan -> m.copy(amount = amount)
                is Budget -> m.copy(amount = amount)
                is Repeat -> m.copy(amount = amount)
                is Habit -> m.copy(amount = amount)
                is Goal -> m.copy(amount = amount)
                is GoalMoney -> m.copy(amount = amount)
                else -> null
            }
            Need.PERSON -> {
                val who = short?.let { person(it.replace(Regex("(?i)^(it'?s |to |from |with )"), "")) ?: personIn(it) } ?: return null
                when (m) {
                    is Loan -> m.copy(person = who, amount = m.amount ?: amount)
                    is Settle -> m.copy(person = who, amount = m.amount ?: amount)
                    is Remove -> m.copy(name = who)
                    else -> null
                }
            }
            Need.NAME -> when (m) {
                is Habit -> short?.let { habit(it.lowercase(), it) }?.takeIf { it.name != null }
                is Category -> short?.let { m.copy(names = names(it)) }?.takeIf { it.names.isNotEmpty() }
                is Repeat -> short?.let { title(thing(it)) }?.let { m.copy(name = it, amount = m.amount ?: amount) }
                is Project -> short?.let { title(it.replace(NUMBER, " ")) }?.let { m.copy(name = it) }
                is Account -> short?.let { title(it.replace(NUMBER, " ").replace(ACCOUNT_FRAME, " ")) }?.let { m.copy(name = it, amount = m.amount ?: amount) }
                is Remove -> short?.let { title(it.replace(REMOVE_FRAME, " ")) }?.let { m.copy(name = it) }
                is Goal -> short?.let { title(it.replace(NUMBER, " ").replace(GOAL_FRAME, " ")) }?.let { m.copy(name = it, amount = m.amount ?: amount) }
                is GoalMoney -> short?.let { title(it.replace(NUMBER, " ").replace(GOAL_FRAME, " ")) }?.let { m.copy(name = it) }
                else -> null
            }
            null -> null
        }
    }

    fun read(text: String, today: LocalDate): Make? {
        val (s, t) = clean(text) ?: return null
        val kind = kind(t) ?: return null
        return readAs(kind, s, today)
    }

    /** Fills in a command somebody else recognised. */
    fun readAs(kind: Kind, text: String, today: LocalDate): Make {
        val s = text.trim().replace('’', '\'').replace(POLITE, "").trimEnd('.', '!', '?').trim()
        val t = s.lowercase()
        return when (kind) {
            Kind.LEND, Kind.BORROW -> loan(s, t, kind == Kind.LEND, today)
            Kind.SETTLE -> Settle(personIn(s), amounts(t).singleOrNull())
            Kind.BUDGET -> Budget(amounts(t).singleOrNull(), word(t.replace(BUDGET_WORDS, " ")), WEEKLY.containsMatchIn(t))
            Kind.REPEAT -> repeat(s, t, today)
            Kind.HABIT -> habit(t, s)
            Kind.CATEGORY -> category(s, t)
            Kind.PROJECT -> Project(
                title(s.replace(PROJECT_FRAME, " ").replace(Regex("(?i)\\b(with|and|of|for|to)?\\s*(a )?budget\\b.*"), " ").replace(NUMBER, " ").replace(Regex("(?i)^\\s*(to|for|called|named|in)\\b"), " ")),
                Regex("\\b(trips?|tour|vacation|holiday)\\b").containsMatchIn(t), amounts(t).singleOrNull(),
            )
            Kind.ACCOUNT -> account(s, t)
            Kind.REMOVE -> remove(s, t)
            Kind.GOAL -> goal(s, t, today)
            Kind.GOAL_MONEY -> goalMoney(s, t)
        }
    }

    /**
     * [m] with the name a model found in the message: the person where the rules saw none, and the name of a payment,
     * category or project, which it cuts out of a long sentence better than they do.
     */
    fun named(m: Make, about: String?): Make = when {
        about == null -> m
        m is Loan && m.person == null -> m.copy(person = person(about))
        m is Settle && m.person == null -> m.copy(person = person(about))
        m is Repeat -> m.copy(name = title(thing(about)) ?: m.name)
        m is Category && m.names.size <= 1 -> names(about).ifEmpty { m.names }.let { m.copy(names = it) }
        m is Project -> m.copy(name = title(about.replace(PROJECT_FRAME, " ")) ?: m.name)
        else -> m
    }

    /** The text without "please" and "can you", or null for a question. */
    private fun clean(text: String): Pair<String, String>? {
        val s = text.trim().replace('’', '\'')
        val short = s.replace(POLITE, "").trim()
            // What phone keyboards and quick fingers make of "lent" and "borrowed".
            .replace(Regex("(?i)^(i )?(?:let|len|lant|landed)(?= (?:\\p{L}+ )?(?:rs\\.? ?|₹ ?)?\\d)")) { it.groupValues[1] + "lent" }.replace(Regex("(?i)\\bb[aou]r+[ao]?wed\\b"), "borrowed")
        if ('?' in s && s.replace(POLITE, "").trim() == s) return null
        val out = short.trimEnd('.', '!', '?').trim()
        val t = out.lowercase()
        return if (QUESTION.containsMatchIn(t)) null else out to t
    }

    private fun kind(t: String): Kind? = when {
        REMOVE.containsMatchIn(t) -> Kind.REMOVE
        GOAL_MONEY.containsMatchIn(t) -> Kind.GOAL_MONEY
        NOT_MAKE.containsMatchIn(t) -> null
        GOAL.containsMatchIn(t) -> Kind.GOAL
        ACCOUNT.containsMatchIn(t) -> Kind.ACCOUNT
        HABIT.containsMatchIn(t) -> Kind.HABIT
        CATEGORY.containsMatchIn(t) && t.none(Char::isDigit) -> Kind.CATEGORY
        PROJECT.containsMatchIn(t) -> Kind.PROJECT
        BUDGET.containsMatchIn(t) && !Regex("\\b(left|remaining|status|over|bacha)\\b").containsMatchIn(t) -> Kind.BUDGET
        LIMIT.containsMatchIn(t) -> Kind.BUDGET
        PAID_BACK.containsMatchIn(t) -> Kind.SETTLE
        BORROWED.containsMatchIn(t) -> Kind.BORROW
        LENT.containsMatchIn(t) -> Kind.LEND
        REPEAT.containsMatchIn(t) || OFTEN.containsMatchIn(t) && t.any(Char::isDigit) && !DONE.containsMatchIn(t) && !DAILY_REMINDER.containsMatchIn(t) -> Kind.REPEAT
        else -> null
    }

    // ---- accounts ----

    private fun account(s: String, t: String): Account {
        val type = when {
            Regex("\\bcredit ?card\\b").containsMatchIn(t) -> com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType.CREDIT_CARD
            Regex("\\b(wallet|paytm|phonepe|gpay)\\b").containsMatchIn(t) -> com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType.WALLET
            Regex("\\b(cash|nakad|naqad)\\b").containsMatchIn(t) -> com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType.CASH
            else -> com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType.BANK
        }
        // "add account HDFC", "add HDFC account", "new account called Savings"
        val named = Regex("(?i)\\b(?:account|wallet)\\s+(?:called|named)?\\s*([\\p{L}][\\p{L}&' ]{1,30}?)(?=\\s+(?:with|having|balance|of|and|that)\\b|\\s*\\d|$)").find(s)?.groupValues?.get(1)
        val before = s.substringBefore(Regex("(?i)\\b(?:account|wallet)\\b").find(s)?.value ?: "\u0000")
        val name = title((named ?: before).replace(NUMBER, " ").replace(ACCOUNT_FRAME, " "))
            ?: if (type == com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType.CASH) "Cash" else null
        val amount = Regex("(?i)\\b(?:with|having|balance(?:\\s+of)?|of|has)\\s+(.*)").find(t)?.let { amounts(it.groupValues[1]).firstOrNull() } ?: amounts(t).singleOrNull()
        return Account(name, amount, type)
    }

    // ---- savings goals ----

    private fun goal(s: String, t: String, today: LocalDate): Goal {
        val by = goalDate(t, today)
        val rest = by?.let { s.removeRange(it.second) } ?: s
        val amount = amounts(rest.lowercase()).singleOrNull()
        val plain = rest.replace(NUMBER, " ").replace(Regex("\\s+"), " ").trim()
        // "save for a new phone": everything after "for" is the name, as written.
        val named = Regex("(?i)\\b(?:for|towards|called|named)\\s+(?:a |an |my |the |our )?(.+)$").find(plain)?.groupValues?.get(1)
            ?.replace(Regex("(?i)\\b(?:savings?\\s+)?goals?\\b|\\b(?:rs|rupees|inr)\\b"), " ")?.let(::title)
        return Goal(named ?: title(plain.replace(GOAL_FRAME, " ")), amount, by?.first)
    }

    private fun goalMoney(s: String, t: String): GoalMoney {
        val out = GOAL_OUT.containsMatchIn(t)
        // The goal's name sits between "in/to/for/out of" and "goal": "put 500 in my phone goal".
        val name = Regex("(?i)\\b(?:in|into|to|towards|for|out of|from)\\s+(?:the\\s+|my\\s+|our\\s+)?([\\p{L}][\\p{L} '&-]{0,30}?)\\s+(?:savings?\\s+)?goal\\b").find(s)?.groupValues?.get(1)
            ?: Regex("(?i)^(?:my\\s+|the\\s+)?([\\p{L}][\\p{L} '&-]{0,30}?)\\s+goal\\b").find(s)?.groupValues?.get(1)
            ?: Regex("(?i)\\bgoal\\s+(?:for\\s+|called\\s+|named\\s+)?([\\p{L}][\\p{L} '&-]{1,30})$").find(s.replace(NUMBER, " ").trim())?.groupValues?.get(1)
        return GoalMoney(name?.let { title(it.replace(GOAL_FRAME, " ")) }, amounts(t).singleOrNull(), out)
    }

    /** "by june", "till december 2027", "in 6 months", "by 10 jan": the day a goal should be reached. */
    private fun goalDate(t: String, today: LocalDate): Pair<LocalDate, IntRange>? {
        due(t, today)?.let { return it }
        val m = Regex("\\b(?:by|till|until|before|in|for)\\s+(?:the\\s+end\\s+of\\s+)?(${MONTHS.joinToString("|")})\\p{L}*(?:\\s+(\\d{4}))?\\b").find(t) ?: return null
        val month = MONTHS.indexOf(m.groupValues[1]) + 1
        var d = LocalDate.of(m.groupValues[2].toIntOrNull() ?: today.year, month, 1).with(TemporalAdjusters.lastDayOfMonth())
        if (m.groupValues[2].isEmpty() && d.isBefore(today)) d = d.plusYears(1)
        return d to m.range
    }

    // ---- taking away ----

    private fun remove(s: String, t: String): Remove {
        val thing = when {
            Regex("\\bhab+it+s?\\b|\\b(aadat|adat|challenge)\\b").containsMatchIn(t) -> Thing.HABIT
            Regex("\\b(budgets?|limit)\\b").containsMatchIn(t) -> Thing.BUDGET
            else -> Thing.LOAN
        }
        return when (thing) {
            // "Amit's loan", "Raj wala udhaar", "the loan with Raj", "loan of Raj"
            Thing.LOAN -> Remove(
                thing,
                Regex("(?i)\\b(\\p{L}{2,20})(?:'s|\\s+(?:wala|wali|wale|ka|ki|ke))\\s+(?:loans?|udhaa?r)").find(s)?.groupValues?.get(1)?.let(::person)
                    ?: personIn(s.replace(REMOVE_WORDS, " "))
                    ?: Regex("(?i)\\b(?:loans?|udhaa?r)\\s+(?:of\\s+)?(\\p{L}{2,20})").find(s.replace(REMOVE_WORDS, " "))?.groupValues?.get(1)?.let(::person),
            )
            Thing.HABIT -> Remove(thing, title(s.replace(REMOVE_FRAME, " ")))
            Thing.BUDGET -> Remove(thing, word(t.replace(REMOVE_WORDS, " ").replace(BUDGET_WORDS, " ")), WEEKLY.containsMatchIn(t))
        }
    }

    // ---- loans ----

    private fun loan(s: String, t: String, lent: Boolean, today: LocalDate): Make {
        val due = due(t, today)
        val rest = due?.let { t.removeRange(it.second) } ?: t
        val sums = amounts(rest)
        if (sums.size > 1 || Regex("(?i)\\bto\\s+\\p{L}+\\s+(and|&|aur)\\s+\\p{Lu}\\p{L}+").containsMatchIn(s)) return OneAtATime
        val person = personIn(s)
        val note = Regex("\\bfor\\s+(?:the\\s+|his\\s+|her\\s+|my\\s+|a\\s+)?(\\p{L}{3,}(?:\\s+\\p{L}{3,})?)").findAll(rest).map { it.groupValues[1] }
            .firstOrNull { n -> !n.equals(person, true) && n.split(" ").none { it in STOP } }
        return Loan(person, lent, sums.singleOrNull(), due?.first, note?.replaceFirstChar(Char::uppercase), !OWED.containsMatchIn(t))
    }

    /** Who a loan is with: behind "to", "from" or "with", before "owes" or "ne", or right after "lent". */
    internal fun personIn(s: String): String? {
        for (r in PERSON) for (m in r.findAll(s)) person(m.groupValues[1])?.let { return it }
        return null
    }

    private fun person(raw: String): String? {
        val words = raw.trim().split(Regex("\\s+")).map { it.trim('.', ',', '\'') }.dropWhile { it.lowercase() in setOf("my", "mere", "meri", "friend", "dost", "mr", "mrs") }
            // "my colleague Sameer" is Sameer; "my brother" alone is Brother.
            .let { w -> if (w.size > 1 && w[0].lowercase() in RELATIONS && w[1].lowercase() !in STOP) w.drop(1) else w }
        val first = words.firstOrNull()?.takeIf { it.length in 2..20 && it.all { c -> c.isLetter() || c == '\'' || c == '-' } && it.lowercase() !in STOP } ?: return null
        // "Raj Sharma": a surname, when both are written like names.
        val last = words.getOrNull(1)?.takeIf { first[0].isUpperCase() && it.firstOrNull()?.isUpperCase() == true && it.lowercase() !in STOP && it.all(Char::isLetter) }
        return listOfNotNull(first.replaceFirstChar(Char::uppercase), last).joinToString(" ")
    }

    /** "till friday", "in 5 days", "for 2 weeks", "by 10 jan", and where it stands. */
    internal fun due(t: String, today: LocalDate): Pair<LocalDate, IntRange>? {
        Regex("\\b(?:in|for|within|after)\\s+(\\d{1,3}|a|one|two|three)\\s+(days?|weeks?|months?)\\b").find(t)?.let { m ->
            val n = m.groupValues[1].toLongOrNull() ?: when (m.groupValues[1]) { "two" -> 2L; "three" -> 3L; else -> 1L }
            val d = when (m.groupValues[2].first()) { 'd' -> today.plusDays(n); 'w' -> today.plusWeeks(n); else -> today.plusMonths(n) }
            return d to m.range
        }
        val by = "\\b(?:(?:due|till|until|til|by|before|return by|back by)\\s+(?:on\\s+|the\\s+)?|on\\s+(?=\\d{1,2}(?:st|nd|rd|th)?\\s+\\p{L}{3}))"
        Regex("$by(tomorrow|tonight|today|next week|next month|month end|end of (?:the )?month|(?:next |this )?(?:${DAYS.keys.joinToString("|")}))\\b").find(t)?.let { m ->
            val w = m.groupValues[1]
            val d = when {
                w == "tomorrow" -> today.plusDays(1)
                w == "today" || w == "tonight" -> today
                w == "next week" -> today.plusWeeks(1)
                w == "next month" -> today.plusMonths(1)
                "end" in w -> today.with(TemporalAdjusters.lastDayOfMonth())
                else -> today.with(TemporalAdjusters.next(DAYS.getValue(w.substringAfterLast(' '))))
            }
            return d to m.range
        }
        Regex("$by(\\d{1,2})(?:st|nd|rd|th)?(?:\\s+(?:of\\s+)?(${MONTHS.joinToString("|")})\\p{L}*)\\b").find(t)?.let { m ->
            val month = MONTHS.indexOf(m.groupValues[2]) + 1
            val d = runCatching { LocalDate.of(today.year, month, m.groupValues[1].toInt()) }.getOrNull() ?: return null
            return (if (d.isBefore(today)) d.plusYears(1) else d) to m.range
        }
        return null
    }

    // ---- recurring ----

    private fun repeat(s: String, t: String, today: LocalDate): Repeat {
        val weekday = Regex("\\b(?:every|each|on|har)\\s+(${DAYS.keys.joinToString("|")})s?\\b").find(t)?.let { DAYS[it.groupValues[1]] }
        val frequency = when {
            Regex("\\b(every ?year|yearly|annual(ly)?|har saal)\\b").containsMatchIn(t) -> Frequency.YEARLY
            weekday != null || Regex("\\b(every ?week|weekly|each week|har (hafte|week))\\b").containsMatchIn(t) -> Frequency.WEEKLY
            Regex("\\b(every ?day|daily|each day|roz|rozana|har (din|roz))\\b").containsMatchIn(t) -> Frequency.DAILY
            else -> Frequency.MONTHLY
        }
        val day = DAY_OF_MONTH.find(t)?.takeIf { frequency == Frequency.MONTHLY }
        val n = day?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toIntOrNull()?.takeIf { it in 1..31 }
        val first = when {
            weekday != null -> today.with(TemporalAdjusters.nextOrSame(weekday))
            n != null -> (0L..1L).map { today.withDayOfMonth(1).plusMonths(it) }.map { it.withDayOfMonth(minOf(n, it.lengthOfMonth())) }.first { !it.isBefore(today) }
            else -> today
        }
        val rest = day?.let { s.removeRange(it.range) } ?: s
        return Repeat(title(thing(rest)), amounts(rest.lowercase()).singleOrNull(), INCOME.containsMatchIn(t), frequency, first, Regex("\\bremind\\b").containsMatchIn(t))
    }

    /** What's left when amounts, dates and command words are gone. */
    private fun thing(s: String) = s.replace(NUMBER, " ").replace(REPEAT_FRAME, " ")

    // ---- habits ----

    private fun habit(t: String, s: String): Habit {
        val body = s.replace(HABIT_FRAME, " ").replace(Regex("\\s+"), " ").trim(' ', ':', ',', '-')
        val b = body.lowercase()
        val amount = amounts(t).singleOrNull()
        val weekly = Regex("\\b(week|weekly|hafte)\\b").containsMatchIn(t)
        fun topic(x: String) = word(x.replace(HABIT_NOISE, " "))
        val name = title(body)
        return when {
            name == null -> Habit(null, HabitRuleType.MANUAL)
            amount != null && Regex("\\b(max(imum)?|limit|under|less|below|within|only|most|more than|upto|up to|spend|kharch\\w*|not)\\b").containsMatchIn(b) -> Habit(name, HabitRuleType.MAX_PER_PERIOD, amount, topic(b), weekly)
            Regex("\\b(log|write|record|track|note|add)\\b.*\\b(expenses?|spending|entries|kharch\\w*|money)\\b").containsMatchIn(b) -> Habit(name, HabitRuleType.LOG_EVERY_DAY)
            Regex("\\bno[- ]?spend(ing)?\\b|\\bspend (nothing|zero)\\b|\\bzero spend\\b").containsMatchIn(b) && topic(b) == null -> Habit(name, HabitRuleType.NO_SPEND_DAY)
            Regex("\\b(no|not|avoid|stop|quit|without|don'?t|never|skip|band)\\b").containsMatchIn(b) -> Habit(name, HabitRuleType.NO_SPEND_CATEGORY, topic = topic(b), weekly = weekly)
            else -> Habit(name, HabitRuleType.MANUAL, weekly = weekly)
        }
    }

    // ---- categories ----

    private fun category(s: String, t: String): Category {
        val under = Regex("(?i)\\b(?:under|inside|in|within)\\s+(?:the\\s+)?([\\p{L}& ]{3,30}?)(?:\\s+categor(?:y|ies))?$").find(s)
        val body = under?.let { s.removeRange(it.range) } ?: s
        return Category(names(body.replace(CATEGORY_FRAME, " ")), Regex("\\bincome\\b").containsMatchIn(t), under?.groupValues?.get(1)?.trim())
    }

    private fun names(s: String): List<String> = s.replace(CATEGORY_FRAME, " ").split(Regex("(?i)\\s*,\\s*|\\s+(?:and|aur)\\s+")).mapNotNull(::title).filter { it.length <= 30 }.distinctBy { it.lowercase() }.take(5)

    // ---- words ----

    private fun title(s: String): String? = s.replace(Regex("\\s+"), " ").trim(' ', ',', '.', ':', '-', '"', '\'', '“', '”').replace(EDGE, "").trim().take(40).takeIf { x -> x.count(Char::isLetter) >= 2 }?.replaceFirstChar(Char::uppercase)

    private fun word(s: String): String? = s.split(Regex("[^\\p{L}]+")).firstOrNull { it.length >= 3 && it !in STOP }

    private fun amounts(t: String): List<BigDecimal> = NUMBER.findAll(t).mapNotNull { m ->
        val n = m.groupValues[1].replace(",", "").toBigDecimalOrNull() ?: return@mapNotNull null
        when (m.groupValues[2].lowercase()) { "k" -> n.multiply(BigDecimal(1000)); "lakh", "lac" -> n.multiply(BigDecimal(100_000)); else -> n }.stripTrailingZeros().takeIf { it.signum() > 0 }
    }.toList()

    private val NUMBER = Regex("(?i)(?<![\\p{L}\\d.,])(?:rs\\.?\\s?|inr\\s?|₹\\s?|\\$\\s?|€\\s?|£\\s?)?(\\d[\\d,]*(?:\\.\\d{1,3})?)\\s?(k|lakh|lac)?(?:\\s?(?:rs|rupees|inr|/-))?(?![\\p{L}\\d%:])")
    private val DAYS = DayOfWeek.entries.associateBy { it.name.lowercase() }
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private const val NAME = "((?:my\\s+)?(?:friend\\s+)?\\p{L}[\\p{L}'-]{1,19}(?:\\s+\\p{L}[\\p{L}'-]{1,19})?)"
    private const val MAKE = "(?:add|create|make|set(?: up)?|start|new|open|track|banao|bana do|start|begin|put|record|save|jodo)"

    /** The most telling places first. */
    private val PERSON = listOf(
        "(?i)\\b$NAME\\s+(?:owes?\\s+me|borrowed|took|lent\\s+me|loaned\\s+me|gave\\s+(?:me|back|it)|has\\s+(?:paid|returned|given)|(?:already\\s+)?paid\\s+(?:me|back|it)|returned|settled|paid\\b)",
        "(?i)\\b$NAME\\s+(?:(?:must|should|will|has\\s+to|have\\s+to|needs?\\s+to)\\s+(?:give|pay|return)|wanted|needed|needs|asked)\\b",
        "(?i)^$NAME\\s+(?:gave|sent|cleared|transferred|repaid)\\b.*\\b(?:back|dues|everything|debt|loan)\\b",
        "(?i)\\b$NAME\\s+(?:ne|ko|se)\\b",
        "(?i)\\b(?:to|from|with)\\s+$NAME",
        "(?i)\\b(?:lent|lend|loaned|loan|owe|repaid|repay|pay\\s+back|paid\\s+back|paid|give|gave|udhaa?r)\\s+$NAME",
    ).map(::Regex)

    private val POLITE = Regex("(?i)^((please|pls|plz|hey|hi|ok|okay|now|so|and|bro|can you|could you|would you|will you|i want to|i want you to|i want|i need to|i need you to|i need|i'd like to|let'?s|just)[, ]+)+|[, ]+(please|pls|plz|for me|now|bro)(?=\\s*[?.!]*$)")
    private val QUESTION = Regex("^(who|what|which|when|where|why|how|did|does|do i|is|are|am|was|has|have i|should|show|list|tell|give me|kitn\\w*|kisne|kisko|kaun|kab|kya|kaise)\\b")
    /** Taking away or asking to see isn't setting something up. */
    private val NOT_MAKE = Regex("^(delete|remove|erase|cancel|undo|stop the|turn off|edit|change (?!.*\\bbudget\\b)|move)\\b")

    /** "delete the loan with Raj", "remove my gym habit", "delete food budget", "Raj wala udhaar hatao". */
    private val REMOVE = Regex("^(?:delete|remove|erase|cancel|drop|hata\\w*|mita\\w*)\\b.*\\b(?:loans?|udhaa?r|hab+it+s?|aadat|budgets?|limit)\\b|\\b(?:loans?|udhaa?r|hab+it+s?|aadat|budgets?)\\b.*\\b(?:delete|remove|hata\\w*|mita\\w*)(?: (?:karo|kar do|do|it))?$")
    private val REMOVE_WORDS = Regex("(?i)\\b(?:delete|remove|erase|cancel|drop|hata\\w*|mita\\w*|karo|kar do|wala|wali|wale|the|my|this|that|loans?|udhaa?r)\\b")
    private val REMOVE_FRAME = Regex("(?i)\\b(?:delete|remove|erase|cancel|drop|hata\\w*|mita\\w*|karo|kar do|do|wala|wali|the|my|this|that|habits?|aadat|adat|challenge|called|named|it)\\b")
    /** "add account HDFC", "create a cash wallet", "new credit card account": no amount before the word account. */
    private val ACCOUNT = Regex("^(?!.*\\b(?:expenses?|entry|entries|spent|paid|transfer|income|salary|to|from|in)\\b)(?:$MAKE\\s+(?:a |an |my |new |another )*(?:[\\p{L}&']+\\s+){0,3}(?:account|wallet)\\b|$MAKE\\s+(?:a |an |my |new )*(?:bank|savings|credit card)\\s+account\\b)")
    private val ACCOUNT_FRAME = Regex("(?i)\\b(?:$MAKE|a|an|my|new|another|account|wallet|called|named|bank|with|balance|having|rs|rupees|inr)\\b")
    /** "new goal phone 30000", "save 30000 for a bike by june", "saving up for a trip". */
    private val GOAL = Regex("^$MAKE\\b.*\\b(?:savings? )?goals?\\b|^(?:i (?:want|need|wanna) to |want to |help me |let me |i'?m )?(?:save|saving)(?: up)?\\b(?:\\s+(?:rs\\.?\\s?|₹\\s?)?\\d[\\d,.]*\\s?k?)?\\s+(?:for|towards)\\b")
    /** "put 500 in my phone goal", "add 2000 to bike goal", "take 1000 out of trip goal", "phone goal mein 500 daalo". */
    private val GOAL_MONEY = Regex(
        "^(?:put|add|save|saved|keep|move|moved|deposit|transfer|take|took|withdraw|use|used)\\b.*\\d.*\\b(?:in|into|to|towards|for|out of|from)\\b.*\\bgoals?\\b" +
            "|\\bgoals?\\b.*\\b(?:mein|me|se)\\b.*\\d|\\bgoals?\\b.*\\d.*\\b(?:daalo|dalo|daal do|nikalo|nikaal\\w*)\\b",
    )
    private val GOAL_OUT = Regex("\\b(?:take|took|taking|withdraw|withdrew|nikal\\w*|out of|remove|removed|use|used)\\b")
    private val GOAL_FRAME = Regex("(?i)\\b(?:$MAKE|save|saving|saved|up|goals?|savings?|for|towards|a|an|my|our|the|new|i|want|need|wanna|to|help|me|let|im|i'm|of|called|named|target|put|in|into|aside|daalo|dalo|mein|me|take|out|from)\\b")
    private val HABIT = Regex("\\bhab+it+s?\\b|\\b(challenge|aadat|adat)\\b|^$MAKE\\b.*\\bno[- ]spend\\b")
    private val HABIT_FRAME = Regex("(?i)^\\s*help me(?:\\s+to)?\\b|\\b(?:daily|every ?day)\\s*$|\\b(?:$MAKE\\s+)?(?:a\\s+|an\\s+|my\\s+|one\\s+|the\\s+)?(?:new\\s+|daily\\s+|weekly\\s+)?(?:hab+it+s?|challenge|aadat|adat)\\b(?:\\s+(?:of|to|for|called|named|that|like|where i))?|^\\s*$MAKE\\b(?:\\s+(?:a|an|my|new))*")
    private val HABIT_NOISE = Regex("\\b(no|not|avoid|stop|quit|without|don'?t|never|skip|spend\\w*|buy\\w*|order\\w*|eat\\w*|max(imum)?|limit|under|less|below|within|only|most|than|more|upto|every|each|per|day|days|daily|week|weekly|month|on|for|rs|rupees|this|money|anything|kharch\\w*|band|using|going|having)\\b")

    private val CATEGORY = Regex("^$MAKE\\b(?!.*\\b(?:entry|expense of|to (?:it|them))\\b).*\\bcategor(?:y|ies)\\b|\\bcategor(?:y|ies)\\s+(?:banao|bana do|add karo|jodo)\\b")
    private val CATEGORY_FRAME = Regex("(?i)\\b(?:$MAKE)\\b|\\b(?:categor(?:y|ies)|something|called|named|name|naam|ki|ka|ke|for|income|expense|expenses|spending|karo|do|please|a|an|the|new|some|two|three|my|one|more|of|as)\\b|[\"“”]")

    private val PROJECT = Regex("^(?:a |my )?(?:trip|tour) to\\b.*\\bbudget\\b|^(?:$MAKE|plan|planning)\\b.*\\b(?:project|trip|tour|vacation)\\b(?!.*\\b(?:expense|entry)\\b)")
    private val PROJECT_FRAME = Regex("(?i)^\\s*(?:$MAKE|plan|planning)\\b(?:\\s+(?:a|an|my|the|new))*|(?:\\b(?:spending|expenses?)\\s+)?\\b(?:as\\s+(?:a\\s+)?)?project\\b|\\b(?:called|named)\\b|\\b(?:next|this)\\s+(?:week|month|year)\\b|\\b(?:spending|expenses?)\\s*$")

    private val BUDGET = Regex("\\bbudgets?\\b")
    private val LIMIT = Regex("^(?:set\\s+(?:a\\s+)?)?(?:monthly\\s+|weekly\\s+|my\\s+)?limit\\b.*\\d|^$MAKE\\b.*\\blimit\\b|^(?:keep|spend)\\b.*\\b(?:under|below|within|max|less than|not more than|only)\\b.*\\d.*\\b(?:month|week)\\b")
    private val BUDGET_WORDS = Regex("\\b(budgets?|under|below|within|max|less|more|than|only|spend|limit|set|make|change|keep|create|add|update|increase|decrease|raise|lower|monthly|month|per|every|each|new|overall|total|weekly|week|rakho|rakh|karo|kar|do|ka|ki|ke|mahine|hafte|banao|bana|spending|expenses?|up)\\b")
    private val WEEKLY = Regex("\\b(weekly|(?:per|every|each|a|this) week|week|hafte)\\b(?<!next week)(?<!last week)")

    private const val LOAN = "(?:loan|udhaa?r|udhaari|karz[ae]?|debt)"
    private val PAID_BACK = Regex("\\b(?:paid|pay|gave|given|give|got|received|returned|return|transferred|sent)\\b.*\\b(?:back|wapas|wapis)\\b|\\b(?:returned|repaid|repay)\\b.*\\b(?:money|\\d|to|me|it)|\\bsettle[ds]?\\b(?:\\s+up)?|\\b(?:wapas|wapis|lauta\\w*|chuka\\w*)\\b.*\\b(?:di\\w*|de|kar\\w*)\\b|\\b(?:lauta|chuka)\\b")
    private val BORROWED = Regex("\\bi(?:'ve| have)? (?:owe|borrowed)\\b|^(?:borrowed|owe)\\b|\\b(?:lent|loaned) me\\b|\\bgave me\\b.*\\b$LOAN\\b|\\b(?:took|take|got)\\b.*\\b$LOAN\\b.*\\bfrom\\b|\\b$LOAN\\b.*\\b(?:from|li[ya]\\w*)\\b|\\bse\\b.*\\b$LOAN\\b|\\bborrow(?:ed)?\\b.*\\bfrom\\s+(?!me\\b)")
    private val RELATIONS = setOf("colleague", "cousin", "roommate", "flatmate", "neighbour", "neighbor", "boss", "brother", "sister", "uncle", "aunt", "classmate", "bhai", "didi")
    private val OWED = Regex("\\bowes?\\b|\\b(?:must|should|has to|have to|needs? to) (?:give|pay|return)\\b")
    private val LENT = Regex("\\b(?<!i )took\\b.*\\b(?:return|back)\\b|\\b(?:must|should|will|has to|have to|needs? to) (?:give|pay|return)(?: it)? (?:back )?(?:to )?me\\b|\\b(?:i(?:'ve| have)? )?(?:lent|loaned)\\b|^lend\\b|\\bowes? me\\b|\\bborrowed\\b|\\btook\\b.*\\bfrom me\\b|\\b(?:gave|give|given)\\b.*\\b$LOAN\\b|\\b$LOAN\\b.*\\b(?:to|di[ya]\\w*|de)\\b|\\bko\\b.*\\b$LOAN\\b|^$MAKE\\b.*\\b$LOAN\\b(?!.*\\b(?:emi|monthly|every)\\b)")

    private val OFTEN = Regex("\\b(every|each|har)\\s*(month|week|day|year|mahine|mahina|hafte|din|saal|roz|\\d{1,2}(?:st|nd|rd|th)|${DayOfWeek.entries.joinToString("|") { it.name.lowercase() }})s?\\b|\\b(monthly|weekly|daily|yearly|annually|roz|rozana)\\b|\\bof (?:every|each) month\\b")
    private val REPEAT = Regex("\\brecurring\\b|\\b(?:repeat|repeats|repeating)\\b.*\\d|^$MAKE\\b.*\\b(?:subscription|emi|sip|auto ?pay)\\b")
    private val DONE = Regex("^(?:i )?(?:paid|spent|bought|got|received|had)\\b(?!.*\\b(?:every|each|har)\\b)")
    /** "remind me every day at 9" is the daily reminder. */
    private val DAILY_REMINDER = Regex("\\bremind\\b.*\\b(?:daily|every ?day|every (?:night|evening|morning))\\b|\\breminders?\\b")
    private val DAY_OF_MONTH = Regex("\\b(?:on|from|every)\\s+(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)?(?:\\s+(?:of\\s+)?(?:every|each|the)?\\s*month)?(?=\\s*$|\\s+(?:of|every|each|for|to|on|for|remind)\\b|\\s*,)|\\b(\\d{1,2})(?:st|nd|rd|th)\\b(?:\\s+of\\s+(?:every|each|the)\\s+month)?|\\b(\\d{1,2})\\s+tarikh\\b", RegexOption.IGNORE_CASE)
    private val REPEAT_FRAME = Regex("(?i)\\b(?:$MAKE|comes?|goes|costs?|due|recurring|repeat(?:s|ing)?|payments?|expenses?|entry|transactions?|rule|every|each|har|months?|weeks?|days?|years?|mahine|mahina|hafte|din|saal|monthly|weekly|daily|yearly|annually|annual|roz|rozana|remind(?:er)?|me|i|pay|paid|paying|get|receive|spend|will|my|the|a|an|of|on|for|from|to|as|is|at|in|it|tarikh|ko|ka|ki|ke|rs|rupees|inr|starting|auto|income|${DayOfWeek.entries.joinToString("|") { it.name.lowercase() }})\\b")
    private val INCOME = Regex("\\b(income|salary|stipend|pension|i (?:get|receive|earn)|received?|credited|pocket money)\\b")
    private val EDGE = Regex("(?i)^(?:(?:a|an|the|to|of|for|on|and|with|called|named|is|it|my)\\s+)+|(?:\\s+(?:a|an|the|to|of|for|on|and|with|is|at|in|my))+$")

    /** Words that are never a person or a subject. */
    private val STOP = (
        "i me my mine we us you he she they them his her him it its this that these those the a an and or of to for on at in by from with back some somebody someone anyone money cash rs inr rupees rupee amount loan loans debt " +
            "udhaar udhar udhaari karz lent lend borrowed borrow owe owes gave give given took take paid pay settle settled settling up add create make set new record save track start open friend friends brother's today yesterday tomorrow tonight " +
            "due till until next week month year day days weeks months now just please pls bank upi gpay phonepe paytm card account also already all everything everyone people who what not has have had is was were will " +
            "aaj kal ko ka ki ke ne se maine mujhe mera meri mere usne unko usko wapas wapis diya diye di de do liya liye li le lauta kar karo hai tha main mai hum full half part again ek one two three his her as per every each monthly weekly daily expense expenses spending total overall"
        ).split(" ").toSet()
}
