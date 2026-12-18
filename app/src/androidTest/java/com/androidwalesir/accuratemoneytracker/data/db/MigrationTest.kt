package com.androidwalesir.accuratemoneytracker.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

/**
 * Validates every exported schema version against the migrations. Add a step for each new version:
 * helper.runMigrationsAndValidate(NAME, n, true, *Migrations.ALL)
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test fun version1SchemaMatchesEntities() {
        helper.createDatabase(NAME, 1).close()
        helper.runMigrationsAndValidate(NAME, 1, true).close()
    }

    /** v1 → v2 adds detected_transactions; existing rows must survive. */
    @Test fun migrate1To2KeepsDataAndAddsDetections() {
        helper.createDatabase(NAME, 1).use { db ->
            db.execSQL(
                "INSERT INTO accounts (id, name, type, currency, openingBalanceMinor, color, icon, isArchived, sortOrder, createdAt, updatedAt) " +
                    "VALUES (1, 'Cash', 'CASH', 'INR', 500, 0, '', 0, 0, 0, 0)"
            )
        }
        helper.runMigrationsAndValidate(NAME, 2, true, Migrations.MIGRATION_1_2).use { db ->
            db.query("SELECT openingBalanceMinor FROM accounts WHERE id = 1").use { c ->
                check(c.moveToFirst() && c.getLong(0) == 500L)
            }
            db.execSQL(
                "INSERT INTO detected_transactions (source, textHash, type, amountMinor, currency, accountId, confidence, status, receivedAt, zoneId, localDate) " +
                    "VALUES ('SMS', 'abc', 'EXPENSE', 100, 'INR', 1, 90, 'PENDING', 0, 'UTC', 20261219)"
            )
        }
    }

    private companion object { const val NAME = "migration-test" }
}
