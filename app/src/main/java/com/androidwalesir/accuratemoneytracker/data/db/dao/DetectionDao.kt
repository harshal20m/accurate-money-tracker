package com.androidwalesir.accuratemoneytracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.androidwalesir.accuratemoneytracker.data.db.entity.DetectedTransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.DetectionStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface DetectionDao {
    /** Returns -1 when the same message (by hash) was seen before. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(d: DetectedTransactionEntity): Long

    @Update
    suspend fun update(d: DetectedTransactionEntity)

    @Query("SELECT * FROM detected_transactions WHERE id = :id")
    suspend fun get(id: Long): DetectedTransactionEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM detected_transactions WHERE textHash = :hash)")
    suspend fun hashExists(hash: String): Boolean

    /** Waiting for the user, newest first (possible duplicates included, so nothing is hidden). */
    @Query("SELECT * FROM detected_transactions WHERE status IN ('PENDING', 'DUPLICATE') ORDER BY receivedAt DESC")
    fun observeOpen(): Flow<List<DetectedTransactionEntity>>

    @Query("SELECT COUNT(*) FROM detected_transactions WHERE status IN ('PENDING', 'DUPLICATE')")
    fun observeOpenCount(): Flow<Int>

    @Query("SELECT * FROM detected_transactions WHERE status IN ('ACCEPTED', 'REJECTED') ORDER BY handledAt DESC LIMIT :limit")
    fun observeHandled(limit: Int = 10): Flow<List<DetectedTransactionEntity>>

    /** Earlier detections of the same amount nearby in time (an SMS and an app alert for one payment). */
    @Query(
        """SELECT * FROM detected_transactions WHERE amountMinor = :amountMinor AND currency = :currency
           AND receivedAt BETWEEN :from AND :to AND status != 'REJECTED'
           AND (type = 'INCOME') = :incoming
           AND (:last4 IS NULL OR last4 IS NULL OR last4 = :last4)"""
    )
    suspend fun similar(amountMinor: Long, currency: String, incoming: Boolean, last4: String?, from: Long, to: Long): List<DetectedTransactionEntity>

    @Query("UPDATE detected_transactions SET status = :status, transactionId = :txId, handledAt = :at WHERE id = :id")
    suspend fun setStatus(id: Long, status: DetectionStatus, txId: Long?, at: Long?)

    @Query("UPDATE detected_transactions SET status = 'DUPLICATE', duplicateOfTxId = :txId WHERE id = :id")
    suspend fun markDuplicate(id: Long, txId: Long)

    /** Housekeeping: handled items are kept a while for "Recently handled", then dropped. */
    @Query("DELETE FROM detected_transactions WHERE status IN ('ACCEPTED', 'REJECTED') AND handledAt < :before")
    suspend fun deleteHandledBefore(before: Long)

}
