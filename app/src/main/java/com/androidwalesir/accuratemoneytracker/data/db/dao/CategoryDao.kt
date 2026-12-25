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

    /** A built-in category, as long as the user hasn't renamed (which clears the key) or archived it. */
    @Query("SELECT id FROM categories WHERE nameResKey = :key AND isArchived = 0 LIMIT 1")
    suspend fun idByKey(key: String): Long?

    @Query("SELECT * FROM categories WHERE parentId IS NULL AND type = :type AND isArchived = 0 ORDER BY sortOrder, id")
    suspend fun topLevel(type: CategoryType): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM categories WHERE parentId = :id")
    suspend fun childCount(id: Long): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM categories WHERE type = :type AND parentId IS :parentId")
    suspend fun nextSortOrder(type: CategoryType, parentId: Long?): Int

    /** Entries (deleted ones too), recurring payments and habits with this category or one below it. */
    @Query(
        """
        SELECT (SELECT COUNT(*) FROM transactions WHERE categoryId IN (SELECT id FROM categories WHERE id = :id OR parentId = :id))
             + (SELECT COUNT(*) FROM recurring_rules WHERE categoryId IN (SELECT id FROM categories WHERE id = :id OR parentId = :id))
             + (SELECT COUNT(*) FROM habits WHERE isArchived = 0 AND categoryId IN (SELECT id FROM categories WHERE id = :id OR parentId = :id))
        """
    )
    suspend fun useCount(id: Long): Int

    @Insert
    suspend fun insert(category: CategoryEntity): Long

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("UPDATE categories SET type = :type WHERE parentId = :parentId")
    suspend fun setChildrenType(parentId: Long, type: CategoryType)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun delete(id: Long)
}
