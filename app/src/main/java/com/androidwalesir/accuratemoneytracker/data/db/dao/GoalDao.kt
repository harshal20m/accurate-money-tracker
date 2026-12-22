package com.androidwalesir.accuratemoneytracker.data.db.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.androidwalesir.accuratemoneytracker.data.db.entity.GoalDepositEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.GoalEntity
import kotlinx.coroutines.flow.Flow

/** A goal with what has been put aside for it so far. */
data class GoalRow(
    @Embedded val goal: GoalEntity,
    val savedMinor: Long,
    /** Day of the last deposit (yyyyMMdd), null before the first. */
    val lastDay: Int?,
)

@Dao
interface GoalDao {
    @Query(
        """
        SELECT g.*, COALESCE(SUM(d.amountMinor), 0) AS savedMinor, MAX(d.localDate) AS lastDay
        FROM goals g LEFT JOIN goal_deposits d ON d.goalId = g.id
        GROUP BY g.id
        ORDER BY COALESCE(SUM(d.amountMinor), 0) >= g.targetMinor, COALESCE(g.deadline, 99999999), g.createdAt
        """
    )
    fun observeGoals(): Flow<List<GoalRow>>

    @Query("SELECT * FROM goals WHERE id = :id")
    suspend fun get(id: Long): GoalEntity?

    @Query("SELECT * FROM goal_deposits WHERE goalId = :goalId ORDER BY localDate DESC, id DESC")
    fun observeDeposits(goalId: Long): Flow<List<GoalDepositEntity>>

    @Query("SELECT * FROM goal_deposits WHERE goalId = :goalId")
    suspend fun deposits(goalId: Long): List<GoalDepositEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(g: GoalEntity): Long

    @Update
    suspend fun update(g: GoalEntity)

    @Query("DELETE FROM goals WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert
    suspend fun insertDeposit(d: GoalDepositEntity): Long

    @Insert
    suspend fun insertDeposits(d: List<GoalDepositEntity>)

    @Query("DELETE FROM goal_deposits WHERE id = :id")
    suspend fun deleteDeposit(id: Long)

    /** Puts a deleted goal back exactly as it was (for Undo). */
    @Transaction
    suspend fun restore(g: GoalEntity, d: List<GoalDepositEntity>) {
        insert(g)
        insertDeposits(d)
    }
}
