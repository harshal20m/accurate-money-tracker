package com.androidwalesir.accuratemoneytracker.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** One table: column names and rows of JSON values (null, number, string, or {"b64": …} for blobs). */
data class TableDump(val columns: List<String>, val rows: List<List<JsonElement>>)

/**
 * The decrypted backup: a zip with
 *  - `manifest.json`: format version, database version, creation time, row counts;
 *  - `data.json`: every table as columns + rows;
 *  - `prefs.json`: settings (typed values);
 *  - `attachments/…`: reserved for receipt files (none are stored by the app yet).
 */
data class BackupArchive(
    val format: Int,
    val dbVersion: Int,
    val createdAt: Long,
    val tables: Map<String, TableDump>,
    val prefs: JsonObject,
) {
    fun toZip(): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray(Charsets.UTF_8)); zip.closeEntry()
            }
            put(MANIFEST, JsonObject(mapOf(
                "app" to JsonPrimitive(APP),
                "format" to JsonPrimitive(format),
                "dbVersion" to JsonPrimitive(dbVersion),
                "createdAt" to JsonPrimitive(createdAt),
                "rows" to JsonObject(tables.mapValues { JsonPrimitive(it.value.rows.size) }),
            )).toString())
            put(DATA, JsonObject(tables.mapValues { (_, t) ->
                JsonObject(mapOf("columns" to JsonArray(t.columns.map(::JsonPrimitive)), "rows" to JsonArray(t.rows.map(::JsonArray))))
            }).toString())
            put(PREFS, prefs.toString())
        }
        return out.toByteArray()
    }

    companion object {
        const val FORMAT = 1
        const val APP = "accurate-money-tracker"
        private const val MANIFEST = "manifest.json"
        private const val DATA = "data.json"
        private const val PREFS = "prefs.json"
        /** Guards against zip bombs: the uncompressed archive may not exceed this. */
        private const val MAX_UNCOMPRESSED = 256L * 1024 * 1024

        /** Parses and validates the structure. Throws [IllegalArgumentException] when something is malformed. */
        fun fromZip(bytes: ByteArray): BackupArchive {
            val entries = mutableMapOf<String, String>()
            var total = 0L
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (e.isDirectory || e.name !in setOf(MANIFEST, DATA, PREFS)) continue
                    val buf = ByteArrayOutputStream()
                    val chunk = ByteArray(64 * 1024)
                    while (true) {
                        val n = zip.read(chunk)
                        if (n < 0) break
                        total += n
                        require(total <= MAX_UNCOMPRESSED) { "Backup too large" }
                        buf.write(chunk, 0, n)
                    }
                    entries[e.name] = buf.toString(Charsets.UTF_8.name())
                }
            }
            val manifest = Json.parseToJsonElement(requireNotNull(entries[MANIFEST]) { "No manifest" }).jsonObject
            require(manifest["app"]?.jsonPrimitive?.content == APP) { "Not this app's backup" }
            val data = Json.parseToJsonElement(requireNotNull(entries[DATA]) { "No data" }).jsonObject
            val tables = data.mapValues { (name, v) ->
                val o = v.jsonObject
                val cols = o.getValue("columns").jsonArray.map { it.jsonPrimitive.content }
                require(cols.isNotEmpty() && cols.all { it.matches(IDENT) }) { "Bad columns in $name" }
                val rows = o.getValue("rows").jsonArray.map { r ->
                    r.jsonArray.also { require(it.size == cols.size) { "Bad row in $name" } }.toList()
                }
                TableDump(cols, rows)
            }
            require(tables.keys.all { it.matches(IDENT) }) { "Bad table name" }
            val counts = manifest["rows"]?.jsonObject
            counts?.forEach { (t, n) -> require(tables[t]?.rows?.size == n.jsonPrimitive.int) { "Row count mismatch in $t" } }
            return BackupArchive(
                format = manifest.getValue("format").jsonPrimitive.int,
                dbVersion = manifest.getValue("dbVersion").jsonPrimitive.int,
                createdAt = manifest.getValue("createdAt").jsonPrimitive.long,
                tables = tables,
                prefs = entries[PREFS]?.let { Json.parseToJsonElement(it).jsonObject } ?: JsonObject(emptyMap()),
            )
        }

        /** Table and column names are interpolated into SQL, so only plain identifiers are accepted. */
        private val IDENT = Regex("[A-Za-z_][A-Za-z0-9_]*")
    }
}
