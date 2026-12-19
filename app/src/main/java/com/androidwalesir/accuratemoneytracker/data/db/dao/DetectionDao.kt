package com.androidwalesir.accuratemoneytracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.androidwalesir.accuratemoneytracker.data.db.entity.DetectedTransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.DetectionStatus
import kotlinx.coroutines.flow.Flow

data class MergedCount(val id: Long, val count: Int)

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

    /** Items for the same amount going the same way, nearby in time (handled ones too, without the messages merged into them). */
    @Query(
        """SELECT * FROM detected_transactions WHERE amountMinor = :amountMinor AND currency = :currency
           AND receivedAt BETWEEN :from AND :to AND status != 'MERGED' AND (type = 'INCOME') = :incoming"""
    )
    suspend fun near(amountMinor: Long, currency: String, incoming: Boolean, from: Long, to: Long): List<DetectedTransactionEntity>

    @Query("SELECT * FROM detected_transactions WHERE mergedInto IN (:ids)")
    suspend fun mergedInto(ids: List<Long>): List<DetectedTransactionEntity>

    /** How many more messages reported each item. */
    @Query("SELECT mergedInto AS id, COUNT(*) AS count FROM detected_transactions WHERE mergedInto IS NOT NULL GROUP BY mergedInto")
    fun observeMergedCounts(): Flow<List<MergedCount>>

    /** Puts merged messages back as items of their own. */
    @Query("UPDATE detected_transactions SET status = 'PENDING', mergedInto = NULL, handledAt = NULL WHERE mergedInto = :id")
    suspend fun separate(id: Long)

    @Query("UPDATE detected_transactions SET status = :status, transactionId = :txId, handledAt = :at WHERE id = :id")
    suspend fun setStatus(id: Long, status: DetectionStatus, txId: Long?, at: Long?)

    @Query("UPDATE detected_transactions SET status = 'DUPLICATE', duplicateOfTxId = :txId WHERE id = :id")
    suspend fun markDuplicate(id: Long, txId: Long)

    @Query("SELECT * FROM detected_transactions WHERE status IN ('ACCEPTED', 'REJECTED')")
    suspend fun handled(): List<DetectedTransactionEntity>

    /** Forgets message texts that aren't needed any more: the item (or the one it was merged into) is handled. */
    @Query(
        """UPDATE detected_transactions SET rawText = NULL WHERE rawText IS NOT NULL AND handledAt < :before
           AND (status != 'MERGED' OR mergedInto NOT IN (SELECT id FROM detected_transactions WHERE status IN ('PENDING', 'DUPLICATE')))"""
    )
    suspend fun wipeTexts(before: Long)

    /** Housekeeping: handled items are kept a while for "Recently handled", then dropped. */
    @Query("DELETE FROM detected_transactions WHERE status IN ('ACCEPTED', 'REJECTED', 'MERGED', 'REMOVED') AND handledAt < :before")
    suspend fun deleteHandledBefore(before: Long)

}
