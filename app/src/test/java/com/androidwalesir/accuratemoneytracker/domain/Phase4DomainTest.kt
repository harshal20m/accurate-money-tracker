package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.backup.BackupArchive
import com.androidwalesir.accuratemoneytracker.backup.BackupCrypto
import com.androidwalesir.accuratemoneytracker.backup.BackupMigrations
import com.androidwalesir.accuratemoneytracker.backup.TableDump
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.data.db.dao.LoanRow
import com.androidwalesir.accuratemoneytracker.data.db.dao.StatRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitCheckinEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitEvaluation
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitPeriod
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitResult
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitRuleType
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendBorrowEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendDirection
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendStatus
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset

class Phase4DomainTest {

    // ---------- Lending ----------

    private fun loan(id: Long, person: Long, name: String, dir: LendDirection, amount: Long, settled: Long, currency: String = "INR") =
        LoanRow(LendBorrowEntity(id, person, dir, amount, currency, 20261201), name, settled)

    @Test fun loanStatusAndDirections() {
        assertEquals(LendStatus.OPEN, LoanMath.status(1000, 0))
        assertEquals(LendStatus.PARTIAL, LoanMath.status(1000, 400))
        assertEquals(LendStatus.SETTLED, LoanMath.status(1000, 1000))
        assertEquals(LendStatus.SETTLED, LoanMath.status(1000, 1200))
        assertEquals(0, LoanMath.outstanding(1000, 1200))
        assertEquals(TransactionType.EXPENSE, LoanMath.openingType(LendDirection.LENT))
        assertEquals(TransactionType.INCOME, LoanMath.settlementType(LendDirection.LENT))
        assertEquals(TransactionType.INCOME, LoanMath.openingType(LendDirection.BORROWED))
        assertEquals(TransactionType.EXPENSE, LoanMath.settlementType(LendDirection.BORROWED))
    }

    @Test fun balancesNetPerPersonAndCurrency() {
        val rows = listOf(
            loan(1, 1, "Ravi", LendDirection.LENT, 5000, 1000),        // Ravi owes 4000
            loan(2, 1, "Ravi", LendDirection.BORROWED, 1500, 0),       // I owe Ravi 1500 → net +2500
            loan(3, 1, "Ravi", LendDirection.LENT, 20, 0, "USD"),
            loan(4, 2, "Asha", LendDirection.LENT, 300, 300),          // settled
            loan(5, 3, "Bea", LendDirection.BORROWED, 700, 200),       // I owe 500
        )
        val b = LoanMath.balances(rows).associateBy { it.name }
        assertEquals(mapOf("INR" to 2500L, "USD" to 20L), b.getValue("Ravi").byCurrency)
        assertEquals(emptyMap<String, Long>(), b.getValue("Asha").byCurrency)
        assertEquals(mapOf("INR" to -500L), b.getValue("Bea").byCurrency)
        // People with something open come first.
        assertEquals("Asha", LoanMath.balances(rows).last().name)
        assertEquals(mapOf("INR" to (4000L to 2000L), "USD" to (20L to 0L)), LoanMath.totals(rows))
    }

    // ---------- Habits ----------

    private val today = LocalDate.of(2026, 12, 18) // a Friday
    private val created = LocalDate.of(2026, 11, 1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    private fun habit(rule: HabitRuleType, period: HabitPeriod = HabitPeriod.DAY, target: Long? = null, cat: Long? = null) =
        HabitEntity(1, "h", rule, target, null, cat, period,
            if (rule == HabitRuleType.MANUAL) HabitEvaluation.MANUAL else HabitEvaluation.AUTO, created)

    private fun spend(day: Int, base: Long?, cat: Long? = 5, top: Long? = cat) =
        StatRow(day.toLong(), TransactionType.EXPENSE, day, base ?: 100, "INR", base, cat, top, 1, null, null)

    private fun progress(h: HabitEntity, rows: List<StatRow>, logged: Set<Int> = emptySet(), checkins: List<HabitCheckinEntity> = emptyList()) =
        HabitEvaluator.progress(h, today, DayOfWeek.MONDAY, ZoneOffset.UTC, rows, logged, checkins, count = 7)

    @Test fun noSpendDayAndStreak() {
        // Spent on the 13th; nothing since. Today is still pending, so the streak is the 4 days 14–17.
        val p = progress(habit(HabitRuleType.NO_SPEND_DAY), listOf(spend(20261213, 500)))
        assertEquals(
            listOf(HabitState.MET, HabitState.MISSED, HabitState.MET, HabitState.MET, HabitState.MET, HabitState.MET, HabitState.PENDING),
            p.history.map { it.state },
        )
        assertEquals(4, p.streak)
        // Spending today breaks it at once.
        val q = progress(habit(HabitRuleType.NO_SPEND_DAY), listOf(spend(20261218, 1)))
        assertEquals(HabitState.MISSED, q.current.state)
        assertEquals(0, q.streak)
    }

    @Test fun categoryRuleMatchesSubcategoriesAndUnconvertedEntries() {
        val h = habit(HabitRuleType.NO_SPEND_CATEGORY, cat = 5)
        // Coffee (9) is a child of Food (5); an unconverted foreign entry still counts as spending.
        val p = progress(h, listOf(spend(20261216, 100, cat = 9, top = 5), spend(20261217, null, cat = 5), spend(20261215, 100, cat = 7)))
        assertEquals(HabitState.MET, p.history[3].state)     // 15th: other category
        assertEquals(HabitState.MISSED, p.history[4].state)  // 16th: subcategory
        assertEquals(HabitState.MISSED, p.history[5].state)  // 17th: unconverted
    }

    @Test fun weeklyLimitUsesBaseAmountsAndWeeks() {
        val h = habit(HabitRuleType.MAX_PER_PERIOD, HabitPeriod.WEEK, target = 1000)
        val rows = listOf(
            spend(20261208, 1200),            // week of Dec 7: over
            spend(20261215, 600), spend(20261217, 300), spend(20261218, null), // this week: 900 + unconverted
        )
        val p = progress(h, rows)
        assertEquals(DateRange(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 20)), p.current.range)
        assertEquals(HabitState.PENDING, p.current.state)
        assertEquals(900, p.currentSpentMinor)
        assertEquals(HabitState.MISSED, p.history[5].state)
        assertTrue(HabitEvaluator.needsNudge(p)) // 90% of the limit
        assertFalse(HabitEvaluator.needsNudge(progress(h, listOf(spend(20261215, 100)))))
    }

    @Test fun logEveryDayManualAndSkips() {
        val log = progress(habit(HabitRuleType.LOG_EVERY_DAY), emptyList(), logged = setOf(20261216, 20261217))
        assertEquals(2, log.streak)
        assertEquals(HabitState.PENDING, log.current.state)
        assertTrue(HabitEvaluator.needsNudge(log))
        assertEquals(HabitState.MISSED, log.history[3].state) // 15th not logged

        val manual = progress(
            habit(HabitRuleType.MANUAL), emptyList(),
            checkins = listOf(
                HabitCheckinEntity(1, 20261215, HabitResult.MET),
                HabitCheckinEntity(1, 20261216, HabitResult.SKIPPED),
                HabitCheckinEntity(1, 20261217, HabitResult.MET),
                HabitCheckinEntity(1, 20261218, HabitResult.MET),
                HabitCheckinEntity(2, 20261214, HabitResult.MET), // another habit
            ),
        )
        // A skip neither adds nor breaks; the 14th has no check-in, so the streak stops there.
        assertEquals(3, manual.streak)
        assertEquals(HabitState.NONE, manual.history[2].state)
    }

    @Test fun periodsBeforeCreationDontCount() {
        val h = habit(HabitRuleType.NO_SPEND_DAY).copy(createdAt = LocalDate.of(2026, 12, 16).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        val p = progress(h, emptyList())
        assertEquals(HabitState.NONE, p.history[0].state)
        assertEquals(2, p.streak)
    }

    // ---------- Backup ----------

    @Test fun cryptoRoundTripAndFailures() {
        val data = "hello backup".toByteArray()
        val enc = BackupCrypto.encrypt(data, "correct horse".toCharArray(), iterations = 10_000)
        assertTrue(BackupCrypto.isBackup(enc))
        assertArrayEquals(data, BackupCrypto.decrypt(enc, "correct horse".toCharArray()))
        assertThrows(BackupCrypto.WrongPasswordException::class.java) { BackupCrypto.decrypt(enc, "wrong".toCharArray()) }
        // The header is authenticated: changing the salt is detected.
        val tampered = enc.copyOf().also { it[12] = (it[12] + 1).toByte() }
        assertThrows(BackupCrypto.WrongPasswordException::class.java) { BackupCrypto.decrypt(tampered, "correct horse".toCharArray()) }
        assertThrows(BackupCrypto.NotABackupException::class.java) { BackupCrypto.decrypt("PK\u0003\u0004 not ours at all".toByteArray(), "x".toCharArray()) }
    }

    @Test fun archiveRoundTripAndValidation() {
        val a = BackupArchive(
            1, 1, 123L,
            mapOf("accounts" to TableDump(listOf("id", "name", "note"), listOf(listOf(JsonPrimitive(1), JsonPrimitive("Cash"), JsonNull)))),
            JsonObject(mapOf("region" to JsonObject(mapOf("t" to JsonPrimitive("s"), "v" to JsonPrimitive("IN"))))),
        )
        val back = BackupArchive.fromZip(a.toZip())
        assertEquals(a, back)
        // Names are interpolated into SQL, so anything but plain identifiers is rejected.
        val evil = a.copy(tables = mapOf("accounts; DROP TABLE x" to a.tables.getValue("accounts")))
        assertThrows(IllegalArgumentException::class.java) { BackupArchive.fromZip(evil.toZip()) }
        assertThrows(Exception::class.java) { BackupArchive.fromZip("not a zip".toByteArray()) }
        assertEquals(3, BackupMigrations.upgrade(a, 3).dbVersion)
    }
}
