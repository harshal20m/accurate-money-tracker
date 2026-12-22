package com.androidwalesir.accuratemoneytracker.core.crash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CrashReportsTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun reportHasWhereItBrokeButNoMessages() {
        val error = RuntimeException("Saving ₹450 for Ramesh failed", IllegalStateException("account Sharma Store"))
        val text = CrashReports.report(error, "main", 0)
        assertTrue(text.contains("java.lang.RuntimeException"))
        assertTrue(text.contains("Caused by: java.lang.IllegalStateException"))
        assertTrue(text.contains("CrashReportsTest"))
        // Messages can carry amounts and names: never in the report.
        assertFalse(text.contains("450"))
        assertFalse(text.contains("Ramesh"))
        assertFalse(text.contains("Sharma"))
    }

    @Test fun aCauseLoopEnds() {
        val a = RuntimeException()
        val b = IllegalStateException(a)
        a.initCause(b)
        assertEquals(2, CrashReports.report(a, "main", 0).lines().count { it.startsWith("java.") || it.startsWith("Caused by") })
    }

    @Test fun onlyTheNewestFiveAreKept() {
        val dir = tmp.newFolder("crashes")
        repeat(7) { CrashReports.save(dir, "report $it"); Thread.sleep(2) }
        val left = dir.listFiles()!!.map { it.readText() }.sorted()
        assertEquals(listOf("report 2", "report 3", "report 4", "report 5", "report 6"), left)
    }
}
