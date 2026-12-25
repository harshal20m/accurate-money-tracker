package com.androidwalesir.accuratemoneytracker.data.repo

import com.androidwalesir.accuratemoneytracker.data.db.dao.AccountDao
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountWithBalance
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccountRepository @Inject constructor(
    private val dao: AccountDao,
    private val clock: Clock,
) {
    fun observeWithBalances(includeArchived: Boolean = false): Flow<List<AccountWithBalance>> =
        dao.observeWithBalances(includeArchived)

    fun observeActive(): Flow<List<AccountEntity>> = dao.observeActive()

    suspend fun get(id: Long) = dao.get(id)
    suspend fun count() = dao.count()

    /** Inserts when id == 0, otherwise updates. Returns the id. */
    suspend fun save(account: AccountEntity): Long {
        val now = clock.millis()
        return if (account.id == 0L) {
            dao.insert(account.copy(createdAt = now, updatedAt = now, sortOrder = dao.nextSortOrder()))
        } else {
            dao.update(account.copy(updatedAt = now)); account.id
        }
    }

    /** Accounts with transactions can only be archived, never deleted (keeps history intact); so can those a recurring payment uses. */
    suspend fun canDelete(id: Long) = dao.useCount(id) == 0

    suspend fun delete(id: Long): Boolean {
        if (!canDelete(id)) return false
        dao.delete(id); return true
    }

    suspend fun setArchived(id: Long, archived: Boolean) {
        val a = dao.get(id) ?: return
        dao.update(a.copy(isArchived = archived, updatedAt = clock.millis()))
    }
}
