package com.androidwalesir.accuratemoneytracker.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.androidwalesir.accuratemoneytracker.data.db.AppDatabase
import com.androidwalesir.accuratemoneytracker.data.db.Migrations
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object  AppModule {

    @Provides @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .addMigrations(*Migrations.ALL)
            .build()

    @Provides fun accountDao(db: AppDatabase) = db.accountDao()
    @Provides fun categoryDao(db: AppDatabase) = db.categoryDao()
    @Provides fun transactionDao(db: AppDatabase) = db.transactionDao()
    @Provides fun tagDao(db: AppDatabase) = db.tagDao()
    @Provides fun statsDao(db: AppDatabase) = db.statsDao()
    @Provides fun budgetDao(db: AppDatabase) = db.budgetDao()
    @Provides fun recurringDao(db: AppDatabase) = db.recurringDao()
    @Provides fun rateDao(db: AppDatabase) = db.rateDao()
    @Provides fun merchantRuleDao(db: AppDatabase) = db.merchantRuleDao()
    @Provides fun projectDao(db: AppDatabase) = db.projectDao()
    @Provides fun lendDao(db: AppDatabase) = db.lendDao()
    @Provides fun habitDao(db: AppDatabase) = db.habitDao()
    @Provides fun goalDao(db: AppDatabase) = db.goalDao()
    @Provides fun detectionDao(db: AppDatabase) = db.detectionDao()
    @Provides fun chatDao(db: AppDatabase) = db.chatDao()
    @Provides fun importDao(db: AppDatabase) = db.importDao()

    @Provides @Singleton
    fun dataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("user_prefs") }

    @Provides @Singleton
    fun clock(): Clock = Clock.systemDefaultZone()
}
