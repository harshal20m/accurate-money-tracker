package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.Frequency
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands.Account
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands.Goal
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands.GoalMoney
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands.Remove
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands.Thing
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitRuleType
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands.Budget
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands.Category
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands.Habit
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands.Loan
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands.Make
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands.Need
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands.Project
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands.Repeat
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands.Settle
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MakeCommandsTest {
    /** A Sunday. */
    private val today = LocalDate.of(2026, 12, 20)
    private fun n(s: String) = BigDecimal(s)

    /** Reports every wrong wording at once. */
    private fun check(vararg cases: Pair<String, Make?>) {
        val wrong = cases.mapNotNull { (text, want) -> MakeCommands.read(text, today).let { got -> if (norm(got) == norm(want)) null else "\"$text\"\n   want $want\n   got  $got" } }
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }

    /** 5000 and 5E+3 are the same amount. */
    private fun norm(m: Make?) = m.toString().replace(Regex("\\d+(\\.\\d+)?E\\+\\d+")) { BigDecimal(it.value).toPlainString() }

    @Test fun loansGiven() = check(
        "I lent 500 to Raj" to Loan("Raj", true, n("500")),
        "lent Raj 500" to Loan("Raj", true, n("500")),
        "lend 2000 to amit for 10 days" to Loan("Amit", true, n("2000"), today.plusDays(10)),
        "gave 1,500 loan to my brother" to Loan("Brother", true, n("1500")),
        "Raj owes me 300 for dinner" to Loan("Raj", true, n("300"), note = "Dinner", moved = false),
        "Neha borrowed 1000 from me till friday" to Loan("Neha", true, n("1000"), LocalDate.of(2026, 12, 25)),
        "add a loan of 5k to Raj Sharma" to Loan("Raj Sharma", true, n("5000")),
        "Raj ko 500 udhaar diya" to Loan("Raj", true, n("500")),
        "add loan" to Loan(null, true, null),
        "can you add a loan for me?" to Loan(null, true, null),
        "i lent 500" to Loan(null, true, n("500")),
        "lent 700 to priya by 10 jan" to Loan("Priya", true, n("700"), LocalDate.of(2027, 1, 10)),
    )

    @Test fun loansTaken() = check(
        "borrowed 800 from Raj" to Loan("Raj", false, n("800")),
        "I owe Neha 250" to Loan("Neha", false, n("250"), moved = false),
        "i owe 250 to neha for movie" to Loan("Neha", false, n("250"), note = "Movie", moved = false),
        "Amit lent me 5000" to Loan("Amit", false, n("5000")),
        "took a loan of 10000 from papa" to Loan("Papa", false, n("10000")),
        "Raj se 500 udhaar liya" to Loan("Raj", false, n("500")),
    )

    @Test fun typingMistakes() = check(
        "let 500 to Karan till friday" to Loan("Karan", true, n("500"), LocalDate.of(2026, 12, 25)),
        "I let Raj 500" to Loan("Raj", true, n("500")),
        "borowed 800 from raj" to Loan("Raj", false, n("800")),
        "barrowed 800 from raj" to Loan("Raj", false, n("800")),
        "let me see" to null, "let it be" to null,
    )

    /** What the real model on the phone was asked, 2026-12-21. The kind and the name behind it are its answers. */
    @Test fun freeWordings() {
        fun read(kind: MakeCommands.Kind, text: String, about: String?) = norm(MakeCommands.named(MakeCommands.readAs(kind, text, today), about))
        assertEquals(norm(Loan("Sameer", true, n("800"))), read(MakeCommands.Kind.LEND, "my colleague sameer wanted 800 so i gave it", "sameer"))
        assertEquals(norm(Loan("Sameer", true, n("800"))), read(MakeCommands.Kind.LEND, "my colleague sameer wanted 800 so i gave it", null))
        assertEquals(norm(Habit("Quit smoking", HabitRuleType.NO_SPEND_CATEGORY, topic = "smoking")), read(MakeCommands.Kind.HABIT, "i want to quit smoking", "smoking"))
        assertEquals(norm(Category(listOf("Cat"), false)), read(MakeCommands.Kind.CATEGORY, "i need something for my cat expenses as category", "cat"))
        assertEquals(norm(Habit("Read a book", HabitRuleType.MANUAL)), read(MakeCommands.Kind.HABIT, "help me read a book daily", "book"))
        assertEquals(norm(Loan("Landlord", false, n("600"), moved = false)), read(MakeCommands.Kind.BORROW, "i have to give 600 to my landlord", "landlord"))
        assertEquals(norm(Project("Wedding", false)), read(MakeCommands.Kind.PROJECT, "i need to track my wedding spending as project", "wedding"))
        check(
            "rohit must give me 350" to Loan("Rohit", true, n("350"), moved = false),
            "sameer gave the money back" to Settle("Sameer", null),
            "wifi bill 799 comes each month" to Repeat("Wifi bill", n("799"), false, Frequency.MONTHLY, today),
            "keep food under 4000 this month" to Budget(n("4000"), "food"),
            "gave the dress back" to Settle(null, null),
            "vikram took 1200 he will return on salary day" to Loan("Vikram", true, n("1200")),
            "trip to kerala next week budget 30000" to Project("Trip to kerala", true, n("30000")),
            "i need to track my wedding spending as project" to Project("Wedding", false),
            "took 500 from atm" to null,
            "keep the change" to null, "spend more time" to null,
        )
    }

    @Test fun severalLoansAreNotGuessed() = check(
        "lent 500 to Raj and 300 to Amit" to MakeCommands.OneAtATime,
        "lent 500 to Raj and Amit" to MakeCommands.OneAtATime,
    )

    @Test fun payingBack() = check(
        "Raj paid me back" to Settle("Raj", null),
        "Raj paid me back 200" to Settle("Raj", n("200")),
        "raj returned 300 to me" to Settle("Raj", n("300")),
        "settle up with Neha" to Settle("Neha", null),
        "got 500 back from Amit" to Settle("Amit", n("500")),
        "i paid back 400 to Priya" to Settle("Priya", n("400")),
        "Raj ne 500 wapas kar diye" to Settle("Raj", n("500")),
    )

    @Test fun budgets() = check(
        "create a budget" to Budget(null, null),
        "create budget" to Budget(null, null),
        "create a budget of 20000" to Budget(n("20000"), null),
        "i want to create a budget for food" to Budget(null, "food"),
        "food budget 5000" to Budget(n("5000"), "food"),
        "make a monthly budget of 5,000 for shopping" to Budget(n("5000"), "shopping"),
        "set weekly budget 2000 for groceries" to Budget(n("2000"), "groceries", true),
        "limit shopping to 3000" to Budget(n("3000"), "shopping"),
        "mahine ka budget 15000 rakho" to Budget(n("15000"), null),
        "change my food budget to 6k" to Budget(n("6000"), "food"),
        "how much budget is left" to null,
        "budget left" to null,
    )

    @Test fun recurring() = check(
        "netflix 199 every month" to Repeat("Netflix", n("199"), false, Frequency.MONTHLY, today),
        "rent 15000 on 1st of every month" to Repeat("Rent", n("15000"), false, Frequency.MONTHLY, LocalDate.of(2027, 1, 1)),
        "add recurring payment gym 1200 monthly on the 25th" to Repeat("Gym", n("1200"), false, Frequency.MONTHLY, LocalDate.of(2026, 12, 25)),
        "salary 50000 every month on 30" to Repeat("Salary", n("50000"), true, Frequency.MONTHLY, LocalDate.of(2026, 12, 30)),
        "milk 60 every day" to Repeat("Milk", n("60"), false, Frequency.DAILY, today),
        "maid 500 every monday" to Repeat("Maid", n("500"), false, Frequency.WEEKLY, LocalDate.of(2026, 12, 21)),
        "remind me to pay rent 15000 every month on 5th" to Repeat("Rent", n("15000"), false, Frequency.MONTHLY, LocalDate.of(2027, 1, 5), true),
        "add a subscription" to Repeat("Subscription", null, false, Frequency.MONTHLY, today),
        "make a recurring expense" to Repeat(null, null, false, Frequency.MONTHLY, today),
        "amazon prime 1499 yearly" to Repeat("Amazon prime", n("1499"), false, Frequency.YEARLY, today),
        "paid 199 for netflix" to null,
        "remind me every day at 9" to null,
        "how much did i spend every month" to null,
    )

    @Test fun habits() = check(
        "make a habit" to Habit(null, HabitRuleType.MANUAL),
        "make habbit of drinking water" to Habit("Drinking water", HabitRuleType.MANUAL),
        "create a habit no swiggy" to Habit("No swiggy", HabitRuleType.NO_SPEND_CATEGORY, topic = "swiggy"),
        "add habit max 300 per day on food" to Habit("Max 300 per day on food", HabitRuleType.MAX_PER_PERIOD, n("300"), "food"),
        "create habit to log my expenses every day" to Habit("Log my expenses", HabitRuleType.LOG_EVERY_DAY),
        "start a no spend day habit" to Habit("No spend day", HabitRuleType.NO_SPEND_DAY),
        "new habit: read 10 pages" to Habit("Read 10 pages", HabitRuleType.MANUAL),
    )

    @Test fun categories() = check(
        "create category Pets" to Category(listOf("Pets"), false),
        "add a new category called Gym" to Category(listOf("Gym"), false),
        "add pets and gardening categories" to Category(listOf("Pets", "Gardening"), false),
        "create an income category freelance" to Category(listOf("Freelance"), true),
        "create new category" to Category(emptyList(), false),
        "add category momos under food" to Category(listOf("Momos"), false, "food"),
        "pets naam ki category banao" to Category(listOf("Pets"), false),
        "change category of coffee to food" to null,
        "add coffee 50 in food category" to null,
    )

    @Test fun projects() = check(
        "create a trip to Goa with budget 20000" to Project("Goa", true, n("20000")).copy(name = "Trip to Goa"),
        "plan a trip to Goa with budget 20000" to Project("Trip to Goa", true, n("20000")),
        "start project Home renovation" to Project("Home renovation", false),
        "create a project" to Project(null, false),
    )

    @Test fun accounts() = check(
        "add account HDFC with 5000" to Account("HDFC", n("5000"), AccountType.BANK),
        "add HDFC account" to Account("HDFC", null, AccountType.BANK),
        "create a new account called Savings" to Account("Savings", null, AccountType.BANK),
        "add a cash wallet" to Account("Cash", null, AccountType.WALLET),
        "add cash account with 2000" to Account("Cash", n("2000"), AccountType.CASH),
        "new credit card account ICICI" to Account("ICICI", null, AccountType.CREDIT_CARD),
        "add a new bank account" to Account(null, null, AccountType.BANK),
    )

    @Test fun goals() = check(
        "save 30000 for a new phone by june" to Goal("New phone", n("30000"), LocalDate.of(2027, 6, 30)),
        "new goal bike 80000" to Goal("Bike", n("80000")),
        "create a savings goal for goa trip 25k in 6 months" to Goal("Goa trip", n("25000"), today.plusMonths(6)),
        "i want to save for a laptop" to Goal("Laptop", null),
        "add a goal" to Goal(null, null),
        "put 500 in my phone goal" to GoalMoney("Phone", n("500")),
        "add 2000 to bike goal" to GoalMoney("Bike", n("2000")),
        "saved 1500 for the goa trip goal" to GoalMoney("Goa trip", n("1500")),
        "take 1000 out of trip goal" to GoalMoney("Trip", n("1000"), out = true),
        "put 500 in my goal" to GoalMoney(null, n("500")),
        "phone goal mein 500 daalo" to GoalMoney("Phone", n("500")),
    )

    @Test fun takingAway() = check(
        "delete the loan with Raj" to Remove(Thing.LOAN, "Raj"),
        "remove Amit's loan" to Remove(Thing.LOAN, "Amit"),
        "Raj wala udhaar hatao" to Remove(Thing.LOAN, "Raj"),
        "delete my gym habit" to Remove(Thing.HABIT, "Gym"),
        "remove habit no swiggy" to Remove(Thing.HABIT, "No swiggy"),
        "delete food budget" to Remove(Thing.BUDGET, "food"),
        "remove the weekly shopping budget" to Remove(Thing.BUDGET, "shopping", weekly = true),
        "delete budget" to Remove(Thing.BUDGET, null),
        "delete loan" to Remove(Thing.LOAN, null),
    )

    @Test fun otherMessagesAreLeftAlone() = check(
        "coffee 120" to null, "dinner 1200 split with Raj and Amit" to null, "who owes me money" to null, "who owes me?" to null,
        "how much did i lend to raj" to null, "gave 200 to the driver" to null, "delete the last one" to null, "paid rent 15000" to null,
        "paid monthly rent 15000" to null, "hello" to null, "bought a gift for my brother 500" to null, "show my loans" to null,
        "got salary 50000" to null, "paid 500 to Raj for lunch" to null, "spent 200 on daily needs" to null, "set reminder daily at 9" to null,
        "can i afford a 5000 phone" to null, "went on a trip 500" to null, "paid home loan emi 12000" to null,
        "add expense 500 to hdfc account" to null, "add 500 to hdfc account" to null, "transfer 2000 from hdfc to cash" to null,
        "delete the last coffee" to null, "show my habits" to null, "how much budget is left" to null,
        "how is my phone goal" to null, "saved 200 on coffee" to null, "bought a phone 30000" to null, "save 500" to null,
    )

    @Test fun missingPartsAreFilledIn() {
        fun ask(first: String, vararg answers: String): Make? {
            var m = MakeCommands.read(first, today)!!
            for (a in answers) m = MakeCommands.fill(m, a, today) ?: return null
            return m
        }
        assertEquals(Need.AMOUNT, MakeCommands.need(MakeCommands.read("create a budget", today)!!))
        assertEquals(norm(Budget(n("20000"), null)), norm(ask("create a budget", "20000")))
        assertEquals(norm(Loan("Raj", true, n("500"))), norm(ask("add loan", "raj", "500")))
        assertEquals(norm(Loan("Raj", true, n("500"))), norm(ask("add loan", "500 to raj")))
        assertEquals(norm(Habit("No swiggy", HabitRuleType.NO_SPEND_CATEGORY, topic = "swiggy")), norm(ask("make a habit", "no swiggy")))
        assertEquals(norm(Category(listOf("Pets"), false)), norm(ask("create new category", "pets")))
        assertEquals(norm(Repeat("Netflix", n("199"), false, Frequency.MONTHLY, today)), norm(ask("make a recurring expense", "netflix 199")))
        assertEquals(norm(Remove(Thing.LOAN, "Raj")), norm(ask("delete loan", "raj")))
        assertEquals(norm(Account("Kotak", null, AccountType.BANK)), norm(ask("add a new bank account", "Kotak")))
        // Something else entirely.
        assertNull(ask("create a budget", "how are you"))
        assertNull(ask("add loan", "who owes me?"))
    }
}
