package com.androidwalesir.accuratemoneytracker.data.repo

import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.GoalDao
import com.androidwalesir.accuratemoneytracker.data.db.dao.GoalRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.GoalDepositEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.GoalEntity
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/** Savings goals. Money put aside is only noted here: accounts never change. */
@Singleton
class GoalRepository @Inject constructor(private val dao: GoalDao, private val clock: Clock) {
    fun observeGoals(): Flow<List<GoalRow>> = dao.observeGoals()
    fun observeDeposits(goalId: Long): Flow<List<GoalDepositEntity>> = dao.observeDeposits(goalId)

    /** Inserts when id == 0, otherwise updates. Returns the id. */
    suspend fun save(g: GoalEntity): Long =
        if (g.id == 0L) dao.insert(g.copy(createdAt = clock.millis())) else { dao.update(g); g.id }

    /** Puts money towards a goal, or takes some out with a negative [minor]. Returns how to take it back. */
    suspend fun deposit(goalId: Long, minor: Long, day: LocalDate = LocalDate.now(clock)): suspend () -> Unit {
        val id = dao.insertDeposit(GoalDepositEntity(goalId = goalId, amountMinor = minor, localDate = DayKey.of(day), createdAt = clock.millis()))
        return { dao.deleteDeposit(id) }
    }

    /** Deletes the goal with what was put aside for it. Returns how to bring both back. */
    suspend fun delete(id: Long): (suspend () -> Unit)? {
        val goal = dao.get(id) ?: return null
        val deposits = dao.deposits(id)
        dao.delete(id)
        return { dao.restore(goal, deposits) }
    }
}
