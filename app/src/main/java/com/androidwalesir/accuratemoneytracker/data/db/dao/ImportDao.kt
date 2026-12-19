package com.androidwalesir.accuratemoneytracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.androidwalesir.accuratemoneytracker.data.db.entity.ImportBatchEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ImportStatus
import com.androidwalesir.accuratemoneytracker.data.db.entity.ImportTemplateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ImportDao {
    @Insert suspend fun insertBatch(b: ImportBatchEntity): Long
    @Query("SELECT * FROM import_batches WHERE id = :id") suspend fun batch(id: Long): ImportBatchEntity?
    @Query("SELECT * FROM import_batches ORDER BY createdAt DESC LIMIT 20") fun observeBatches(): Flow<List<ImportBatchEntity>>
    @Query("UPDATE import_batches SET status = :status WHERE id = :id") suspend fun setStatus(id: Long, status: ImportStatus)
    @Query("UPDATE import_batches SET rowsImported = :imported, rowsSkipped = :skipped WHERE id = :id")
    suspend fun setCounts(id: Long, imported: Int, skipped: Int)

    /** Undo or redo a whole import (soft delete, like single deletes). */
    @Query("UPDATE transactions SET isDeleted = :deleted, updatedAt = :at WHERE importBatchId = :batchId")
    suspend fun setBatchDeleted(batchId: Long, deleted: Boolean, at: Long): Int

    @Insert suspend fun insertTemplate(t: ImportTemplateEntity): Long
    @Update suspend fun updateTemplate(t: ImportTemplateEntity)
    @Query("SELECT * FROM import_templates ORDER BY name") suspend fun templates(): List<ImportTemplateEntity>
    @Query("SELECT * FROM import_templates ORDER BY name") fun observeTemplates(): Flow<List<ImportTemplateEntity>>
    @Query("DELETE FROM import_templates WHERE id = :id") suspend fun deleteTemplate(id: Long)

    /** Money already recorded for an account in a date range (both directions, transfers included), for dedupe. */
    @Query(
        """SELECT localDate, amountMinor, CASE WHEN type = 'INCOME' THEN 1 ELSE 0 END AS incoming FROM transactions
           WHERE accountId = :accountId AND isDeleted = 0 AND localDate BETWEEN :from AND :to
           UNION ALL
           SELECT localDate, COALESCE(toAmountMinor, amountMinor) AS amountMinor, 1 AS incoming FROM transactions
           WHERE toAccountId = :accountId AND type = 'TRANSFER' AND isDeleted = 0 AND localDate BETWEEN :from AND :to"""
    )
    suspend fun existing(accountId: Long, from: Int, to: Int): List<ExistingTx>
}

data class ExistingTx(val localDate: Int, val amountMinor: Long, val incoming: Boolean)
