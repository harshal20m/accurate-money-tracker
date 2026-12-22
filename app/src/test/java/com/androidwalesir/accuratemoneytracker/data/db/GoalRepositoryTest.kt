package com.androidwalesir.accuratemoneytracker.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.androidwalesir.accuratemoneytracker.data.db.entity.GoalEntity
import com.androidwalesir.accuratemoneytracker.data.repo.GoalRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GoalRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var goals: GoalRepository
    private val clock = Clock.fixed(Instant.parse("2026-12-23T10:00:00Z"), ZoneOffset.UTC)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build()
        goals = GoalRepository(db.goalDao(), clock)
    }

    @After fun tearDown() = db.close()

    private fun goal(name: String, target: Long, deadline: Int? = null) = GoalEntity(name = name, icon = "📱", color = 0, targetMinor = target, currency = "INR", deadline = deadline, createdAt = 0)
    private suspend fun saved() = goals.observeGoals().first().associate { it.goal.name to it.savedMinor }

    @Test fun moneyGoesInAndOutAndDeletingCanBeUndone() = runBlocking {
        val phone = goals.save(goal("Phone", 3_000_000))
        goals.save(goal("Trip", 1_000_000))
        goals.deposit(phone, 500_000)
        val undoOut = goals.deposit(phone, -100_000, LocalDate.of(2026, 12, 24))
        assertEquals(mapOf("Phone" to 400_000L, "Trip" to 0L), saved())
        assertEquals("last deposit day", 20261224, goals.observeGoals().first().first { it.goal.id == phone }.lastDay)
        undoOut(); assertEquals(500_000L, saved()["Phone"])

        val undoDelete = goals.delete(phone)!!
        assertEquals(setOf("Trip"), saved().keys)
        assertTrue("its deposits went with it", db.goalDao().deposits(phone).isEmpty())
        undoDelete()
        assertEquals("back as it was", 500_000L, saved()["Phone"])
        assertEquals(phone, goals.observeGoals().first().first { it.goal.name == "Phone" }.goal.id)
    }

    @Test fun reachedGoalsGoLast() = runBlocking {
        val done = goals.save(goal("Done", 1000))
        goals.save(goal("Later", 5000, deadline = 20271201))
        goals.save(goal("Soon", 5000, deadline = 20270101))
        goals.deposit(done, 1000)
        assertEquals(listOf("Soon", "Later", "Done"), goals.observeGoals().first().map { it.goal.name })
    }
}
