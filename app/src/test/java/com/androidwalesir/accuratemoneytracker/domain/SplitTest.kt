package com.androidwalesir.accuratemoneytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SplitTest {
    private fun split(vararg p: Pair<String, Long?>, paidBy: String? = null) = Split(p.map { SplitPerson(it.first, it.second) }, paidBy)

    @Test fun sharesAlwaysAddUp() {
        assertEquals(SplitMath.Shares(40_000, listOf(40_000, 40_000)), SplitMath.shares(120_000, split("Raj" to null, "Amit" to null)))
        assertEquals("the odd paisa is the user's", SplitMath.Shares(33_334, listOf(33_333, 33_333)), SplitMath.shares(100_000, split("Raj" to null, "Amit" to null)))
        for (total in listOf(1_001L, 99_999L, 7L)) for (n in 1..6) {
            val s = SplitMath.shares(total, Split(List(n) { SplitPerson("P$it") }))!!
            assertEquals(total, s.mine + s.others.sum())
        }
    }

    @Test fun typedSharesAreKept() {
        assertEquals(SplitMath.Shares(35_000, listOf(50_000, 35_000)), SplitMath.shares(120_000, split("Raj" to 50_000L, "Amit" to null)))
        assertEquals(SplitMath.Shares(70_000, listOf(50_000)), SplitMath.shares(120_000, split("Raj" to 50_000L)))
        assertNull("nothing left for the user", SplitMath.shares(120_000, split("Raj" to 120_000L)))
        assertNull(SplitMath.shares(120_000, split("Raj" to 80_000L, "Amit" to 60_000L)))
        assertNull(SplitMath.shares(120_000, split("Raj" to Long.MAX_VALUE, "Amit" to Long.MAX_VALUE)))
        assertNull(SplitMath.shares(120_000, split("Raj" to 0L)))
        assertNull("nobody to split with", SplitMath.shares(120_000, Split()))
        assertNull("2 paise can't be three shares", SplitMath.shares(2, split("Raj" to null, "Amit" to null)))
    }

    @Test fun whoOwesWhom() {
        assertEquals(listOf("Raj" to 40_000L, "Amit" to 40_000L), SplitMath.debts(120_000, split("Raj" to null, "Amit" to null)))
        assertEquals("only the user's own share, to the friend who paid", listOf("Raj" to 40_000L), SplitMath.debts(120_000, split("Raj" to null, "Amit" to null, paidBy = "Raj")))
    }

    private fun check(text: String, people: String, rest: String, paidBy: String? = null) {
        val r = SplitReader.read(text) ?: throw AssertionError("not a split: $text")
        assertEquals(text, people, r.split.people.joinToString(", ") { it.name })
        assertEquals(text, rest, r.rest)
        assertEquals(text, paidBy, r.split.paidBy)
    }

    @Test fun readsTheFriends() {
        check("dinner 1200 split with Raj and Amit", "Raj, Amit", "dinner 1200")
        check("split dinner 1200 with raj, amit and priya equally", "Raj, Amit, Priya", "dinner 1200")
        check("split 1200 with Raj for dinner", "Raj", "1200 for dinner")
        check("dinner 1200 with Raj and Amit, split", "Raj, Amit", "dinner 1200")
        check("cab 300 yesterday shared with Neha", "Neha", "cab 300 yesterday")
        check("Split pizza 900 between me, Raj and Amit", "Raj, Amit", "pizza 900")
        check("movie 800 split with Raj Sharma on card", "Raj Sharma", "movie 800 on card")
        check("dinner 1200 split with Raj, coffee 50", "Raj", "dinner 1200, coffee 50")
    }

    @Test fun readsHinglish() {
        check("Raj aur Amit ke saath 1200 ka dinner split", "Raj, Amit", "1200 ka dinner")
        check("1200 ka khana raj ke sath baant diya", "Raj", "1200 ka khana")
    }

    @Test fun readsWhoPaid() {
        check("Raj paid 1200 for dinner, split", "Raj", "1200 for dinner", paidBy = "Raj")
        check("dinner 1200 paid by raj split with raj and amit", "Raj, Amit", "dinner 1200", paidBy = "Raj")
        check("I paid 1200 for dinner split with Raj", "Raj", "I paid 1200 for dinner")
        check("dinner 1200 paid by card, split with Raj", "Raj", "dinner 1200 paid by card")
    }

    @Test fun asksWhenNobodyIsNamed() {
        check("split dinner 1200", "", "dinner 1200")
        check("dinner 1200 split with my friends", "", "dinner 1200")
        check("dinner 1200 split between 3 people", "", "dinner 1200")
        check("dinner 1200 split with 3 friends", "", "dinner 1200")
    }

    @Test fun otherMessagesAreLeftAlone() {
        for (t in listOf("share market 5000", "dinner 1200 with Raj", "shares 5000", "lent Raj 500", "divided highway toll 60", "coffee 120 and cab 90"))
            assertNull(t, SplitReader.read(t))
    }
}
