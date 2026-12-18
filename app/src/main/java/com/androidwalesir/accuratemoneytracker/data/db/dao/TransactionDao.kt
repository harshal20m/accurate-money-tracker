package com.androidwalesir.accuratemoneytracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity

/** Phase 1 only needs inserts (tests, account balances). Queries arrive with the calendar in Phase 2. */
@Dao
interface TransactionDao {
    @Insert
    suspend fun insert(tx: TransactionEntity): Long
}
