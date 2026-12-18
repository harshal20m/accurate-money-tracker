package com.androidwalesir.accuratemoneytracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.androidwalesir.accuratemoneytracker.data.db.entity.TagEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionTagEntity

@Dao
interface TagDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: TagEntity): Long

    @Query("SELECT id FROM tags WHERE name = :name COLLATE NOCASE")
    suspend fun idOf(name: String): Long?

    @Query("SELECT t.name FROM tags t JOIN transaction_tags x ON x.tagId = t.id WHERE x.transactionId = :txId ORDER BY t.name")
    suspend fun namesFor(txId: Long): List<String>

    @Query("DELETE FROM transaction_tags WHERE transactionId = :txId")
    suspend fun clearFor(txId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun link(link: TransactionTagEntity)
}
