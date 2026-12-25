package com.androidwalesir.accuratemoneytracker.backup

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.androidwalesir.accuratemoneytracker.data.db.AppDatabase
import com.androidwalesir.accuratemoneytracker.data.prefs.SetupItem
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.work.WorkScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

enum class BackupError {
    WRONG_PASSWORD, NOT_A_BACKUP, NEWER_VERSION, CORRUPT, IO,
    /** Android closed the app while the file was being chosen, and the password went with it. */
    INTERRUPTED,
}

class BackupException(val error: BackupError, cause: Throwable? = null) : Exception(error.name, cause)

/** What a backup file holds, shown before the user confirms a restore. */
data class BackupInfo(val createdAt: Long, val transactions: Int, val accounts: Int)

/**
 * Local encrypted backup and restore via the Storage Access Framework. Nothing leaves the device:
 * the user picks where the file goes (Downloads, a USB drive, their own cloud app).
 *
 * Restore replaces everything in one database transaction: tables are cleared and refilled, foreign
 * keys are checked before commit, and any failure rolls back to the data as it was.
 * Backups from an older database version are upgraded by [BackupMigrations] first.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val store: DataStore<Preferences>,
    private val prefs: UserPrefsRepository,
    private val scheduler: WorkScheduler,
    private val clock: Clock,
) {
    suspend fun create(uri: Uri, password: CharArray) = withContext(Dispatchers.IO) {
        val bytes = createBytes(password)
        try {
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } ?: throw IOException("No stream")
        } catch (e: Exception) {
            throw BackupException(BackupError.IO, e)
        }
        prefs.setLastBackup(clock.millis())
        prefs.markSetupDone(SetupItem.BACKUP)
    }

    /** After a backup that failed: removes the file the picker had made for it, if it's still empty. In a list it would look like a backup. */
    suspend fun removeIfEmpty(uri: Uri) {
        withContext(Dispatchers.IO) {
            runCatching {
                val size = context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize }
                if (size == 0L) DocumentsContract.deleteDocument(context.contentResolver, uri)
            }
        }
    }

    /** The encrypted archive in memory (for Google Drive). */
    suspend fun createBytes(password: CharArray): ByteArray = withContext(Dispatchers.IO) {
        val sdb = db.openHelper.readableDatabase
        val tables = db.withTransaction { tableNames(sdb).associateWith { dump(sdb, it) } }
        val archive = BackupArchive(BackupArchive.FORMAT, sdb.version, clock.millis(), tables, exportPrefs())
        BackupCrypto.encrypt(archive.toZip(), password)
    }

    /** Decrypts and validates without changing anything. */
    suspend fun inspect(uri: Uri, password: CharArray): BackupInfo = inspectBytes(read(uri), password)

    suspend fun inspectBytes(bytes: ByteArray, password: CharArray): BackupInfo = withContext(Dispatchers.Default) {
        val a = decode(bytes, password)
        BackupInfo(a.createdAt, a.tables["transactions"]?.rows?.size ?: 0, a.tables["accounts"]?.rows?.size ?: 0)
    }

    suspend fun restore(uri: Uri, password: CharArray) = restoreBytes(read(uri), password)

    suspend fun restoreBytes(bytes: ByteArray, password: CharArray) = withContext(Dispatchers.IO) {
        val archive = BackupMigrations.upgrade(decode(bytes, password), db.openHelper.readableDatabase.version)
        try {
            db.withTransaction { replaceAll(db.openHelper.writableDatabase, archive) }
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw BackupException(BackupError.CORRUPT, e)
        }
        importPrefs(archive.prefs)
        scheduler.onAppStart()
        scheduler.catchUp()
        scheduler.refreshWidgets()
    }

    private suspend fun read(uri: Uri): ByteArray = try {
        withContext(Dispatchers.IO) { readLimited(uri) }
    } catch (e: Exception) {
        throw BackupException(BackupError.IO, e)
    }

    private fun decode(bytes: ByteArray, password: CharArray): BackupArchive {
        val zip = try {
            BackupCrypto.decrypt(bytes, password)
        } catch (_: BackupCrypto.WrongPasswordException) {
            throw BackupException(BackupError.WRONG_PASSWORD)
        } catch (e: BackupCrypto.NotABackupException) {
            throw BackupException(BackupError.NOT_A_BACKUP, e)
        }
        val archive = try {
            BackupArchive.fromZip(zip)
        } catch (e: Exception) {
            throw BackupException(BackupError.CORRUPT, e)
        }
        if (archive.format > BackupArchive.FORMAT || archive.dbVersion > db.openHelper.readableDatabase.version) {
            throw BackupException(BackupError.NEWER_VERSION)
        }
        return archive
    }

    private fun readLimited(uri: Uri): ByteArray {
        val out = ByteArrayOutputStream()
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > MAX_FILE) throw IOException("File too large")
            }
        } ?: throw IOException("No stream")
        return out.toByteArray()
    }

    // ---- database ----

    private fun tableNames(sdb: SupportSQLiteDatabase): List<String> =
        sdb.query("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name").use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }.filterNot { it in INTERNAL_TABLES || it.startsWith("sqlite_") }

    private fun dump(sdb: SupportSQLiteDatabase, table: String): TableDump =
        sdb.query("SELECT * FROM `$table`").use { c ->
            val cols = c.columnNames.toList()
            // Bank message texts stay on the phone.
            val private = if (table == "detected_transactions") cols.indexOf("rawText") else -1
            val rows = buildList {
                while (c.moveToNext()) add(cols.indices.map { i -> if (i == private) JsonNull else value(c, i) })
            }
            TableDump(cols, rows)
        }

    private fun value(c: Cursor, i: Int): JsonElement = when (c.getType(i)) {
        Cursor.FIELD_TYPE_NULL -> JsonNull
        Cursor.FIELD_TYPE_INTEGER -> JsonPrimitive(c.getLong(i))
        Cursor.FIELD_TYPE_FLOAT -> JsonPrimitive(c.getDouble(i))
        Cursor.FIELD_TYPE_BLOB -> JsonObject(mapOf("b64" to JsonPrimitive(Base64.encodeToString(c.getBlob(i), Base64.NO_WRAP))))
        else -> JsonPrimitive(c.getString(i))
    }

    private data class Column(val name: String, val required: Boolean)

    private fun columns(sdb: SupportSQLiteDatabase, table: String): Map<String, Column> =
        sdb.query("PRAGMA table_info(`$table`)").use { c ->
            val name = c.getColumnIndexOrThrow("name")
            val notNull = c.getColumnIndexOrThrow("notnull")
            val default = c.getColumnIndexOrThrow("dflt_value")
            val pk = c.getColumnIndexOrThrow("pk")
            buildMap {
                while (c.moveToNext()) {
                    val n = c.getString(name)
                    // A NOT NULL column without a default must come from the backup (an INTEGER PK can be generated).
                    put(n, Column(n, c.getInt(notNull) == 1 && c.isNull(default) && c.getInt(pk) == 0))
                }
            }
        }

    private fun replaceAll(sdb: SupportSQLiteDatabase, a: BackupArchive) {
        val current = tableNames(sdb)
        if (!a.tables.keys.all { it in current }) throw BackupException(BackupError.CORRUPT)
        // Foreign keys are checked once at commit, so tables can be filled in any order.
        sdb.execSQL("PRAGMA defer_foreign_keys = ON")
        current.forEach { sdb.execSQL("DELETE FROM `$it`") }
        for ((table, dump) in a.tables) {
            val cols = columns(sdb, table)
            val missing = cols.values.filter { it.required && it.name !in dump.columns }
            if (missing.isNotEmpty()) throw BackupException(BackupError.CORRUPT)
            val keep = dump.columns.withIndex().filter { it.value in cols }
            for (row in dump.rows) {
                val cv = ContentValues(keep.size)
                for ((i, col) in keep) put(cv, col, row[i])
                sdb.insert(table, SQLiteDatabase.CONFLICT_ABORT, cv)
            }
        }
        sdb.query("PRAGMA foreign_key_check").use { if (it.moveToFirst()) throw BackupException(BackupError.CORRUPT) }
    }

    private fun put(cv: ContentValues, col: String, v: JsonElement) {
        when {
            v is JsonNull -> cv.putNull(col)
            v is JsonObject -> cv.put(col, Base64.decode(v.getValue("b64").jsonPrimitive.content, Base64.NO_WRAP))
            v is JsonPrimitive && v.isString -> cv.put(col, v.content)
            v is JsonPrimitive -> v.longOrNull?.let { cv.put(col, it) } ?: cv.put(col, v.double)
            else -> throw BackupException(BackupError.CORRUPT)
        }
    }

    // ---- settings ----

    private suspend fun exportPrefs(): JsonObject {
        val all = store.data.first().asMap()
        return JsonObject(all.filterKeys { it.name !in UserPrefsRepository.NOT_BACKED_UP }.mapNotNull { (k, v) ->
            val typed: Pair<String, JsonElement> = when (v) {
                is Boolean -> "b" to JsonPrimitive(v)
                is Int -> "i" to JsonPrimitive(v)
                is Long -> "l" to JsonPrimitive(v)
                is Float -> "f" to JsonPrimitive(v)
                is Double -> "d" to JsonPrimitive(v)
                is String -> "s" to JsonPrimitive(v)
                is Set<*> -> "ss" to JsonArray(v.map { JsonPrimitive(it.toString()) })
                else -> return@mapNotNull null
            }
            k.name to JsonObject(mapOf("t" to JsonPrimitive(typed.first), "v" to typed.second))
        }.toMap())
    }

    private suspend fun importPrefs(json: JsonObject) {
        store.edit { p ->
            p.asMap().keys.filter { it.name !in UserPrefsRepository.NOT_BACKED_UP }.forEach { p.remove(it) }
            for ((name, e) in json) {
                if (name in UserPrefsRepository.NOT_BACKED_UP) continue
                runCatching { setTyped(p, name, e.jsonObject) }
            }
        }
    }

    private fun setTyped(p: MutablePreferences, name: String, o: JsonObject) {
        val v = o.getValue("v")
        when (o.getValue("t").jsonPrimitive.content) {
            "b" -> p[booleanPreferencesKey(name)] = v.jsonPrimitive.boolean
            "i" -> p[intPreferencesKey(name)] = v.jsonPrimitive.int
            "l" -> p[longPreferencesKey(name)] = v.jsonPrimitive.long
            "f" -> p[floatPreferencesKey(name)] = v.jsonPrimitive.double.toFloat()
            "d" -> p[doublePreferencesKey(name)] = v.jsonPrimitive.double
            "s" -> p[stringPreferencesKey(name)] = v.jsonPrimitive.content
            "ss" -> p[stringSetPreferencesKey(name)] = v.jsonArray.map { it.jsonPrimitive.content }.toSet()
        }
    }

    private companion object {
        val INTERNAL_TABLES = setOf("android_metadata", "room_master_table")
        const val MAX_FILE = 200L * 1024 * 1024
    }
}

/**
 * Upgrades an archive written by an older database version, one step per version, mirroring the Room
 * migrations. Add a step here whenever a Room migration renames/reshapes data (added columns with defaults
 * need nothing: missing columns get their defaults on insert).
 */
object BackupMigrations {
    // 1 → 2 only added detected_transactions, 2 → 3 import_batches and import_templates: an older archive
    // simply has no rows for them. 3 → 5 only added nullable columns to detected_transactions.
    // 8 → 9 added goals and goal_deposits: older archives have no rows for them either.
    private val steps: Map<Int, (BackupArchive) -> BackupArchive> = emptyMap()

    fun upgrade(a: BackupArchive, to: Int): BackupArchive {
        var cur = a
        while (cur.dbVersion < to) {
            val step = steps[cur.dbVersion]
            cur = (step?.invoke(cur) ?: cur).copy(dbVersion = cur.dbVersion + 1)
        }
        return cur
    }
}
