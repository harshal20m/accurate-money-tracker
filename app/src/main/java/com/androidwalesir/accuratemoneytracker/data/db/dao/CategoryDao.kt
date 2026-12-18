package com.androidwalesir.accuratemoneytracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE (:includeArchived = 1 OR isArchived = 0) ORDER BY type, sortOrder, id")
    fun observeAll(includeArchived: Boolean = false): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun get(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories WHERE parentId IS NULL AND type = :type AND isArchived = 0 ORDER BY sortOrder, id")
    suspend fun topLevel(type: CategoryType): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM categories WHERE parentId = :id")
    suspend fun childCount(id: Long): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM categories WHERE type = :type AND parentId IS :parentId")
    suspend fun nextSortOrder(type: CategoryType, parentId: Long?): Int

    @Query("SELECT COUNT(*) FROM transactions WHERE categoryId = :id OR categoryId IN (SELECT id FROM categories WHERE parentId = :id)")
    suspend fun transactionCount(id: Long): Int

    @Insert
    suspend fun insert(category: CategoryEntity): Long

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("UPDATE categories SET type = :type WHERE parentId = :parentId")
    suspend fun setChildrenType(parentId: Long, type: CategoryType)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun delete(id: Long)
}
