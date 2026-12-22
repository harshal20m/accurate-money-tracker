package com.androidwalesir.accuratemoneytracker.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** All schema migrations, in order. Register each in [ALL] and add a step to MigrationTest. */
object Migrations {

    /** v2 (Phase 5): detected_transactions for the auto-detection review inbox. */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `detected_transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`source` TEXT NOT NULL, `textHash` TEXT NOT NULL, `sender` TEXT, `type` TEXT NOT NULL, " +
                    "`amountMinor` INTEGER NOT NULL, `currency` TEXT NOT NULL, `last4` TEXT, `merchant` TEXT, `paymentMode` TEXT, " +
                    "`accountId` INTEGER, `toAccountId` INTEGER, `categoryId` INTEGER, `projectId` INTEGER, " +
                    "`confidence` INTEGER NOT NULL, `status` TEXT NOT NULL, `duplicateOfTxId` INTEGER, `transactionId` INTEGER, " +
                    "`receivedAt` INTEGER NOT NULL, `zoneId` TEXT NOT NULL, `localDate` INTEGER NOT NULL, `handledAt` INTEGER, " +
                    "FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , " +
                    "FOREIGN KEY(`toAccountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , " +
                    "FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , " +
                    "FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , " +
                    "FOREIGN KEY(`transactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )"
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_detected_transactions_textHash` ON `detected_transactions` (`textHash`)")
            for (col in listOf("status", "accountId", "toAccountId", "categoryId", "projectId", "transactionId")) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_detected_transactions_$col` ON `detected_transactions` (`$col`)")
            }
        }
    }

    /** v3 (Phase 6): statement imports (one batch per import, undoable) and saved column mappings. */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `import_batches` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fileName` TEXT NOT NULL, " +
                    "`templateId` TEXT, `accountId` INTEGER, `fromDate` INTEGER NOT NULL, `toDate` INTEGER NOT NULL, " +
                    "`rowsTotal` INTEGER NOT NULL, `rowsImported` INTEGER NOT NULL, `rowsSkipped` INTEGER NOT NULL, " +
                    "`reconciliation` TEXT NOT NULL, `status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_import_batches_accountId` ON `import_batches` (`accountId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `import_templates` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                    "`definition` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
            )
        }
    }

    /** v4: several messages about one payment share one detection (reference number, link to the first message). */
    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `detected_transactions` ADD COLUMN `refNo` TEXT")
            db.execSQL("ALTER TABLE `detected_transactions` ADD COLUMN `mergedInto` INTEGER")
        }
    }

    /** v5: the message text of waiting detections, for "Fix with AI". */
    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `detected_transactions` ADD COLUMN `rawText` TEXT")
        }
    }

    /** v6: the history of Tell AI. */
    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `chats` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                    "`isPinned` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_chats_updatedAt` ON `chats` (`updatedAt`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `chat_turns` (`chatId` INTEGER NOT NULL, `turn` INTEGER NOT NULL, `said` TEXT NOT NULL, `reply` TEXT NOT NULL, " +
                    "`fromAi` INTEGER NOT NULL, PRIMARY KEY(`chatId`, `turn`), FOREIGN KEY(`chatId`) REFERENCES `chats`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
        }
    }

    /** v7: loans that came from splitting a bill know their entry. */
    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `lend_borrow` ADD COLUMN `splitTxId` INTEGER")
        }
    }

    /** v8: settled loans can be taken off the list. */
    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `lend_borrow` ADD COLUMN `isRemoved` INTEGER NOT NULL DEFAULT 0")
        }
    }

    /** v9: savings goals and the money put aside for them. */
    val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `icon` TEXT NOT NULL, `color` INTEGER NOT NULL, " +
                    "`targetMinor` INTEGER NOT NULL, `currency` TEXT NOT NULL, `deadline` INTEGER, `createdAt` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `goal_deposits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `goalId` INTEGER NOT NULL, `amountMinor` INTEGER NOT NULL, " +
                    "`localDate` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`goalId`) REFERENCES `goals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_goal_deposits_goalId` ON `goal_deposits` (`goalId`)")
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
}
