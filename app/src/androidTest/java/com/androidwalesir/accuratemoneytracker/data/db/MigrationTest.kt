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
        helper.runMigrationsAndValidate(NAME, 1, true, *Migrations.ALL).close()
    }

    private companion object { const val NAME = "migration-test" }
}
