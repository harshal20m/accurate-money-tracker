package com.androidwalesir.accuratemoneytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PayeeReaderTest {
    @Test fun namesInTheUsersWords() {
        val wrong = listOf(
            "uber 240 yesterday" to "Uber", "groceries 900 from dmart" to "DMart", "groceries 900 from sharma store" to "Sharma Store",
            "paid 500 to Ramesh for repair" to "Ramesh", "lunch 350 at barbeque nation on card" to "Barbeque Nation", "sent 200 to my mom" to "Mom",
            "ramesh ko 500 diye" to "Ramesh", "got 5000 from Acme" to "Acme",
            // Rather nothing than a wrong name.
            "coffee 120" to null, "train 500 to delhi" to null, "flight 4000 from delhi to mumbai" to null, "lunch 200 at home" to null, "cab 300 from airport" to null,
            "paid 900 from hdfc" to null, "salary 50000" to null, "snacks 50 at 5pm" to null,
        ).mapNotNull { (t, want) -> PayeeReader.read(t, listOf("HDFC Bank", "Cash")).let { got -> if (got == want) null else "$t: want $want, got $got" } }
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }
}
