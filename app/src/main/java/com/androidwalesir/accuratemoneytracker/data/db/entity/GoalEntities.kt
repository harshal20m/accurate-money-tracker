package com.androidwalesir.accuratemoneytracker.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Something the user saves up for. What is saved is the sum of its [GoalDepositEntity] rows: money put aside on
 * paper, like a budget. Accounts don't change, so no balance can go wrong.
 */
@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val icon: String,
    val color: Int,
    val targetMinor: Long,
    val currency: String,
    /** yyyyMMdd, or null for "whenever". */
    val deadline: Int? = null,
    val createdAt: Long,
)

/** Money put towards a goal; negative when some was taken out again. */
@Entity(
    tableName = "goal_deposits",
    foreignKeys = [ForeignKey(entity = GoalEntity::class, parentColumns = ["id"], childColumns = ["goalId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("goalId")],
)
data class GoalDepositEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    val amountMinor: Long,
    /** yyyyMMdd (DayKey). */
    val localDate: Int,
    val createdAt: Long,
)
