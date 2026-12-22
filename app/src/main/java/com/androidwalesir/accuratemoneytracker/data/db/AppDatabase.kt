package com.androidwalesir.accuratemoneytracker.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.androidwalesir.accuratemoneytracker.data.db.dao.AccountDao
import com.androidwalesir.accuratemoneytracker.data.db.dao.CategoryDao
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionDao
import com.androidwalesir.accuratemoneytracker.data.db.entity.*

/**
 * Schema history lives in app/schemas (exported JSON). Every version bump needs a Migration in
 * [Migrations] and a MigrationTestHelper test. Never use fallbackToDestructiveMigration.
 */
@Database(
    version = 9,
    exportSchema = true,
    entities = [
        AccountEntity::class, CategoryEntity::class, ProjectEntity::class, RecurringRuleEntity::class,
        PersonEntity::class, LendBorrowEntity::class, TransactionEntity::class, TagEntity::class,
        TransactionTagEntity::class, BudgetEntity::class, HabitEntity::class, HabitCheckinEntity::class,
        ExchangeRateEntity::class, MerchantRuleEntity::class,
        DetectedTransactionEntity::class,
        ImportBatchEntity::class, ImportTemplateEntity::class,
        ChatEntity::class, ChatTurnEntity::class,
        GoalEntity::class, GoalDepositEntity::class,
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun tagDao(): com.androidwalesir.accuratemoneytracker.data.db.dao.TagDao
    abstract fun statsDao(): com.androidwalesir.accuratemoneytracker.data.db.dao.StatsDao
    abstract fun budgetDao(): com.androidwalesir.accuratemoneytracker.data.db.dao.BudgetDao
    abstract fun recurringDao(): com.androidwalesir.accuratemoneytracker.data.db.dao.RecurringDao
    abstract fun rateDao(): com.androidwalesir.accuratemoneytracker.data.db.dao.RateDao
    abstract fun merchantRuleDao(): com.androidwalesir.accuratemoneytracker.data.db.dao.MerchantRuleDao
    abstract fun projectDao(): com.androidwalesir.accuratemoneytracker.data.db.dao.ProjectDao
    abstract fun lendDao(): com.androidwalesir.accuratemoneytracker.data.db.dao.LendDao
    abstract fun habitDao(): com.androidwalesir.accuratemoneytracker.data.db.dao.HabitDao
    abstract fun detectionDao(): com.androidwalesir.accuratemoneytracker.data.db.dao.DetectionDao
    abstract fun clearDao(): com.androidwalesir.accuratemoneytracker.data.db.dao.ClearDao
    abstract fun chatDao(): com.androidwalesir.accuratemoneytracker.data.db.dao.ChatDao
    abstract fun importDao(): com.androidwalesir.accuratemoneytracker.data.db.dao.ImportDao
    abstract fun goalDao(): com.androidwalesir.accuratemoneytracker.data.db.dao.GoalDao

    companion object {
        const val NAME = "money.db"
    }
}
