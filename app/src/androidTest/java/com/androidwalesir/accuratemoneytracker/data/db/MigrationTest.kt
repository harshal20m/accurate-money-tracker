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

    @Test fun migrate1To3AddsImportTables() {
        helper.createDatabase(NAME, 1).use { db ->
            db.execSQL(
                "INSERT INTO accounts (id, name, type, currency, openingBalanceMinor, color, icon, isArchived, sortOrder, createdAt, updatedAt) " +
                    "VALUES (1, 'Bank', 'BANK', 'INR', 0, 0, '', 0, 0, 0, 0)"
            )
        }
        helper.runMigrationsAndValidate(NAME, 3, true, Migrations.MIGRATION_1_2, Migrations.MIGRATION_2_3).use { db ->
            db.execSQL(
                "INSERT INTO import_batches (fileName, accountId, fromDate, toDate, rowsTotal, rowsImported, rowsSkipped, reconciliation, status, createdAt) " +
                    "VALUES ('s.csv', 1, 20261201, 20261218, 3, 2, 1, 'OK', 'DONE', 0)"
            )
            db.execSQL("INSERT INTO import_templates (name, definition, createdAt, updatedAt) VALUES ('Mine', '{}', 0, 0)")
            db.query("SELECT COUNT(*) FROM import_batches").use { c -> check(c.moveToFirst() && c.getInt(0) == 1) }
        }
    }

    /** v3 → v5: waiting detections survive, with the new columns empty. */
    @Test fun migrate3To5KeepsDetections() {
        helper.createDatabase(NAME, 3).use { db ->
            db.execSQL(
                "INSERT INTO detected_transactions (source, textHash, type, amountMinor, currency, confidence, status, receivedAt, zoneId, localDate) " +
                    "VALUES ('SMS', 'abc', 'EXPENSE', 100, 'INR', 90, 'PENDING', 0, 'UTC', 20261219)"
            )
        }
        helper.runMigrationsAndValidate(NAME, 5, true, Migrations.MIGRATION_3_4, Migrations.MIGRATION_4_5).use { db ->
            db.query("SELECT status, refNo, mergedInto, rawText FROM detected_transactions").use { c ->
                check(c.moveToFirst() && c.getString(0) == "PENDING" && c.isNull(1) && c.isNull(2) && c.isNull(3))
            }
        }
    }

    /** v5 → v6 adds the chat history; deleting a chat takes its messages along. */
    @Test fun migrate5To6AddsChats() {
        helper.createDatabase(NAME, 5).close()
        helper.runMigrationsAndValidate(NAME, 6, true, Migrations.MIGRATION_5_6).use { db ->
            db.execSQL("PRAGMA foreign_keys = ON")
            db.execSQL("INSERT INTO chats (id, title, isPinned, createdAt, updatedAt) VALUES (1, 'hello', 0, 0, 0)")
            db.execSQL("INSERT INTO chat_turns (chatId, turn, said, reply, fromAi) VALUES (1, 1, 'hello', 'Hi!', 1)")
            db.execSQL("DELETE FROM chats")
            db.query("SELECT COUNT(*) FROM chat_turns").use { c -> check(c.moveToFirst() && c.getInt(0) == 0) }
        }
    }

    /** v6 → v8: loans stay, belong to no split and are on the list. */
    @Test fun migrate6To8KeepsLoans() {
        helper.createDatabase(NAME, 6).use { db ->
            db.execSQL("INSERT INTO people (id, name) VALUES (1, 'Raj')")
            db.execSQL("INSERT INTO lend_borrow (id, personId, direction, amountMinor, currency, localDate, status) VALUES (1, 1, 'LENT', 500, 'INR', 20261220, 'OPEN')")
        }
        helper.runMigrationsAndValidate(NAME, 8, true, Migrations.MIGRATION_6_7, Migrations.MIGRATION_7_8).use { db ->
            db.query("SELECT amountMinor, splitTxId, isRemoved FROM lend_borrow").use { c -> check(c.moveToFirst() && c.getLong(0) == 500L && c.isNull(1) && c.getInt(2) == 0) }
        }
    }

    /** v8 → v9: the goal tables arrive empty, the rest stays; deleting a goal takes its deposits along. */
    @Test fun migrate8To9AddsGoals() {
        helper.createDatabase(NAME, 8).use { db ->
            db.execSQL("INSERT INTO people (id, name) VALUES (1, 'Raj')")
        }
        helper.runMigrationsAndValidate(NAME, 9, true, Migrations.MIGRATION_8_9).use { db ->
            db.query("SELECT COUNT(*) FROM people").use { c -> check(c.moveToFirst() && c.getInt(0) == 1) }
            db.execSQL("PRAGMA foreign_keys = ON")
            db.execSQL("INSERT INTO goals (id, name, icon, color, targetMinor, currency, deadline, createdAt) VALUES (1, 'Phone', '📱', 0, 3000000, 'INR', NULL, 0)")
            db.execSQL("INSERT INTO goal_deposits (goalId, amountMinor, localDate, createdAt) VALUES (1, 500000, 20261223, 0)")
            db.execSQL("DELETE FROM goals")
            db.query("SELECT COUNT(*) FROM goal_deposits").use { c -> check(c.moveToFirst() && c.getInt(0) == 0) }
        }
    }

    private companion object { const val NAME = "migration-test" }
}
