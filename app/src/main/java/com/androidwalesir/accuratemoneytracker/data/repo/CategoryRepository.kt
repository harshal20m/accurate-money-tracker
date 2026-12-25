package com.androidwalesir.accuratemoneytracker.data.repo

import androidx.room.withTransaction
import com.androidwalesir.accuratemoneytracker.core.locale.DefaultCategories
import com.androidwalesir.accuratemoneytracker.data.db.AppDatabase
import com.androidwalesir.accuratemoneytracker.data.db.dao.CategoryDao
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CategoryRepository @Inject constructor(
    private val db: AppDatabase,
    private val dao: CategoryDao,
) {
    fun observeAll(includeArchived: Boolean = false): Flow<List<CategoryEntity>> = dao.observeAll(includeArchived)
    suspend fun get(id: Long) = dao.get(id)
    suspend fun topLevel(type: CategoryType) = dao.topLevel(type)

    /** Inserts the region's default set once (no-op if any category exists). */
    suspend fun seedDefaultsIfEmpty(region: String) = db.withTransaction {
        if (dao.count() > 0) return@withTransaction
        DefaultCategories.forRegion(region).forEachIndexed { i, seed ->
            val type = if (seed.income) CategoryType.INCOME else CategoryType.EXPENSE
            val parentId = dao.insert(
                CategoryEntity(name = seed.key, nameResKey = seed.key, icon = seed.icon, color = seed.color, type = type, sortOrder = i)
            )
            seed.children.forEachIndexed { j, child ->
                dao.insert(
                    CategoryEntity(parentId = parentId, name = child.key, nameResKey = child.key, icon = child.icon, color = child.color, type = type, sortOrder = j)
                )
            }
        }
    }

    suspend fun save(category: CategoryEntity): Long = db.withTransaction {
        if (category.id == 0L) {
            dao.insert(category.copy(sortOrder = dao.nextSortOrder(category.type, category.parentId)))
        } else {
            dao.update(category)
            // children always share their parent's type
            dao.setChildrenType(category.id, category.type)
            category.id
        }
    }

    /** Categories in use can only be archived, and stay an expense or income category. */
    suspend fun canDelete(id: Long) = dao.useCount(id) == 0

    suspend fun delete(id: Long): Boolean {
        if (!canDelete(id)) return false
        dao.delete(id); return true
    }

    suspend fun setArchived(id: Long, archived: Boolean) {
        val c = dao.get(id) ?: return
        dao.update(c.copy(isArchived = archived))
    }

    suspend fun hasChildren(id: Long) = dao.childCount(id) > 0
}
