package com.androidwalesir.accuratemoneytracker.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Update
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ExchangeRateEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.MerchantRuleEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringRuleEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TagEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionTagEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import kotlinx.coroutines.flow.Flow

/** The columns statistics need, one row per income/expense transaction. Built by [StatsQuery]. */
data class StatRow(
    val id: Long,
    val type: TransactionType,
    val localDate: Int,
    val amountMinor: Long,
    val currency: String,
    val baseAmountMinor: Long?,
    val categoryId: Long?,
    /** The top-level category (the category itself when it has no parent). */
    val topCategoryId: Long?,
    val accountId: Long,
    val paymentMode: String?,
    val merchant: String?,
)

/** An expense, for finding what repeats ([com.androidwalesir.accuratemoneytracker.domain.Repeats]) and for the forecast. */
data class SpendRow(
    val id: Long, val localDate: Int, val amountMinor: Long, val currency: String, val baseAmountMinor: Long?, val merchant: String?, val note: String?,
    val categoryId: Long?, val categoryKey: String?, val topCategoryKey: String?, val accountId: Long, val paymentMode: String?, val recurringRuleId: Long?,
)

@Dao
interface StatsDao {
    /** What the monthly totals and budgets count as spent, since [fromDay], oldest first. */
    @Query(
        """SELECT t.id, t.localDate, t.amountMinor, t.currency, t.baseAmountMinor, t.merchant, t.note, t.categoryId, c.nameResKey AS categoryKey,
          COALESCE(top.nameResKey, c.nameResKey) AS topCategoryKey, t.accountId, t.paymentMode, t.recurringRuleId
        FROM transactions t
        LEFT JOIN categories c ON c.id = t.categoryId
        LEFT JOIN categories top ON top.id = c.parentId
        LEFT JOIN projects p ON p.id = t.projectId
        WHERE t.isDeleted = 0 AND t.type = 'EXPENSE' AND t.lendBorrowId IS NULL AND (p.id IS NULL OR p.excludeFromMonthlyStats = 0) AND t.localDate >= :fromDay
        ORDER BY t.localDate, t.id""",
    )
    fun observeSpending(fromDay: Int): Flow<List<SpendRow>>

    @RawQuery(observedEntities = [TransactionEntity::class, CategoryEntity::class, ProjectEntity::class, TransactionTagEntity::class])
    fun observe(query: SupportSQLiteQuery): Flow<List<StatRow>>

    @RawQuery
    suspend fun get(query: SupportSQLiteQuery): List<StatRow>

    /** Distinct currencies used by income/expense transactions (for the currency filter). */
    @Query("SELECT DISTINCT currency FROM transactions WHERE isDeleted = 0 AND type != 'TRANSFER' ORDER BY currency")
    fun observeCurrencies(): Flow<List<String>>

    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE")
    fun observeTags(): Flow<List<TagEntity>>
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY categoryId IS NOT NULL, id")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE isActive = 1")
    suspend fun active(): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE id = :id")
    suspend fun get(id: Long): BudgetEntity?

    @Upsert
    suspend fun upsert(budget: BudgetEntity): Long

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface RecurringDao {
    @Query("SELECT * FROM recurring_rules ORDER BY isActive DESC, nextDueLocalDate, id")
    fun observeAll(): Flow<List<RecurringRuleEntity>>

    @Query("SELECT * FROM recurring_rules WHERE isActive = 1 AND nextDueLocalDate <= :day")
    suspend fun due(day: Int): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_rules WHERE id = :id")
    suspend fun get(id: Long): RecurringRuleEntity?

    @Insert
    suspend fun insert(rule: RecurringRuleEntity): Long

    @Update
    suspend fun update(rule: RecurringRuleEntity)

    @Delete
    suspend fun delete(rule: RecurringRuleEntity)
}

@Dao
interface RateDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rates: List<ExchangeRateEntity>)

    /** The newest set of rates for [base]. */
    @Query("SELECT * FROM exchange_rates WHERE base = :base AND date = (SELECT MAX(date) FROM exchange_rates WHERE base = :base)")
    fun observeLatest(base: String): Flow<List<ExchangeRateEntity>>

    @Query("SELECT * FROM exchange_rates WHERE base = :base AND date = (SELECT MAX(date) FROM exchange_rates WHERE base = :base)")
    suspend fun latest(base: String): List<ExchangeRateEntity>

    @Query("DELETE FROM exchange_rates WHERE base = :base AND date < :keepFrom")
    suspend fun prune(base: String, keepFrom: Int)
}

@Dao
interface MerchantRuleDao {
    @Query("SELECT * FROM merchant_rules WHERE merchantKey = :key")
    suspend fun get(key: String): MerchantRuleEntity?

    @Upsert
    suspend fun upsert(rule: MerchantRuleEntity)
}
