package com.androidwalesir.accuratemoneytracker.importer

import com.androidwalesir.accuratemoneytracker.detection.MerchantNames
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.androidwalesir.accuratemoneytracker.data.db.AppDatabase
import com.androidwalesir.accuratemoneytracker.data.db.dao.CategoryDao
import com.androidwalesir.accuratemoneytracker.data.db.dao.ImportDao
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.ImportBatchEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ImportStatus
import com.androidwalesir.accuratemoneytracker.data.db.entity.ImportTemplateEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ReconciliationResult
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionSource
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.domain.BuildResult
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.domain.TransactionBuilder
import com.androidwalesir.accuratemoneytracker.domain.TransactionInput
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.time.Clock
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** A statement file after extraction. */
sealed interface LoadedFile {
    val name: String
    data class Table(override val name: String, val table: RawTable) : LoadedFile
    /** PDF text, one line per text line; parsed by [PdfLineParser]. */
    data class PdfText(override val name: String, val text: String) : LoadedFile
    data class NeedsPassword(override val name: String, val wrong: Boolean) : LoadedFile
    data class Failed(override val name: String, val reason: Reason) : LoadedFile
    enum class Reason { TOO_LARGE, OLD_EXCEL, UNREADABLE, EMPTY }
}

/** One preview line. [amountMinor] is signed in the account's currency: negative = money out. */
data class ImportRow(
    val index: Int,
    val date: java.time.LocalDate,
    val description: String,
    val merchant: String,
    val amountMinor: Long,
    val categoryId: Long?,
    val include: Boolean,
    val duplicate: Boolean,
    /** Merchant or category came from the AI engine (shown with a mark until the user confirms). */
    val aiSuggested: Boolean = false,
)

/**
 * Statement import, the Android side: read the file, find the layout, prepare preview rows (dedupe and
 * categories), and write the confirmed rows as one undoable batch.
 */
@Singleton
class ImportRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val dao: ImportDao,
    private val categories: CategoryDao,
    private val transactions: TransactionRepository,
    private val prefs: UserPrefsRepository,
    private val clock: Clock,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun batches(): Flow<List<ImportBatchEntity>> = dao.observeBatches()

    /** Reads [uri]. A PDF that needs a password returns [LoadedFile.NeedsPassword]; the password is never kept. */
    suspend fun load(uri: Uri, password: String? = null): LoadedFile = withContext(Dispatchers.IO) {
        val name = displayName(uri)
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)!!.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_BYTES) return@runCatching null
                }
                out.toByteArray()
            }
        }.getOrElse { return@withContext LoadedFile.Failed(name, LoadedFile.Reason.UNREADABLE) }
            ?: return@withContext LoadedFile.Failed(name, LoadedFile.Reason.TOO_LARGE)
        if (bytes.isEmpty()) return@withContext LoadedFile.Failed(name, LoadedFile.Reason.EMPTY)
        when {
            bytes.startsWith("%PDF".toByteArray()) -> pdf(name, bytes, password)
            bytes.startsWith(byteArrayOf(0x50, 0x4B)) -> runCatching { LoadedFile.Table(name, XlsxReader.read(ByteArrayInputStream(bytes))) }
                .getOrDefault(LoadedFile.Failed(name, LoadedFile.Reason.UNREADABLE))
            bytes.startsWith(byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte())) -> LoadedFile.Failed(name, LoadedFile.Reason.OLD_EXCEL)
            else -> LoadedFile.Table(name, CsvReader.read(decode(bytes)))
        }.let { if (it is LoadedFile.Table && it.table.rows.none { r -> r.any(String::isNotBlank) }) LoadedFile.Failed(name, LoadedFile.Reason.EMPTY) else it }
    }

    private fun pdf(name: String, bytes: ByteArray, password: String?): LoadedFile {
        PDFBoxResourceLoader.init(context)
        return try {
            PDDocument.load(ByteArrayInputStream(bytes), password.orEmpty()).use { doc ->
                val text = PDFTextStripper().apply { sortByPosition = true }.getText(doc)
                if (text.isBlank()) LoadedFile.Failed(name, LoadedFile.Reason.EMPTY) else LoadedFile.PdfText(name, text)
            }
        } catch (e: InvalidPasswordException) {
            LoadedFile.NeedsPassword(name, wrong = password != null)
        } catch (e: Exception) {
            LoadedFile.Failed(name, LoadedFile.Reason.UNREADABLE)
        }
    }

    /** UTF-8 when valid, else Windows-1252 (common for bank exports). */
    private fun decode(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
    } catch (e: CharacterCodingException) {
        String(bytes, Charset.forName("windows-1252"))
    }

    private fun ByteArray.startsWith(prefix: ByteArray) = size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

    private fun displayName(uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment ?: "statement"

    /** Built-in templates (JSON files in assets/templates), then the user's saved ones. */
    suspend fun templates(): List<StatementTemplate> = withContext(Dispatchers.IO) {
        val builtIn = context.assets.list("templates").orEmpty().filter { it.endsWith(".json") }.mapNotNull { f ->
            runCatching { json.decodeFromString(StatementTemplate.serializer(), context.assets.open("templates/$f").bufferedReader().use { it.readText() }) }.getOrNull()
        }
        val user = dao.templates().mapNotNull { e -> runCatching { json.decodeFromString(StatementTemplate.serializer(), e.definition) }.getOrNull() }
        // User templates first: they were saved for exactly this layout.
        user + builtIn
    }

    suspend fun match(table: RawTable): Pair<StatementTemplate, ColumnMapping>? =
        templates().firstNotNullOfOrNull { t -> t.resolve(table)?.let { t to it } }

    suspend fun saveTemplate(name: String, table: RawTable, mapping: ColumnMapping): StatementTemplate {
        val now = clock.millis()
        val id = dao.insertTemplate(ImportTemplateEntity(name = name, definition = "{}", createdAt = now, updatedAt = now))
        val t = StatementTemplate.fromMapping("user:$id", name, table, mapping)
        dao.updateTemplate(ImportTemplateEntity(id = id, name = name, definition = json.encodeToString(StatementTemplate.serializer(), t), createdAt = now, updatedAt = now))
        return t
    }

    suspend fun categories(): List<CategoryEntity> = categories.observeAll().first()

    /** Preview rows: amounts in minor units, likely duplicates unticked, a category for every row. */
    suspend fun prepare(parsed: ParsedStatement, account: AccountEntity): List<ImportRow> {
        val currency = CurrencyCode(account.currency)
        val rows = parsed.rows.mapNotNull { r ->
            runCatching { Amounts.toMinor(r.amount, currency.minorUnits) }.getOrNull()?.takeIf { it != 0L }?.let { r to it }
        }
        if (rows.isEmpty()) return emptyList()
        val from = rows.minOf { it.first.date }.minusDays(ImportDedupe.MAX_DAYS)
        val to = rows.maxOf { it.first.date }.plusDays(ImportDedupe.MAX_DAYS)
        val existing = dao.existing(account.id, DayKey.of(from), DayKey.of(to)).map { ImportDedupe.Existing(DayKey.toDate(it.localDate), it.amountMinor, it.incoming) }
        val dupes = ImportDedupe.duplicates(rows.map { it.first.date to it.second }, existing)
        val cats = categories()
        return rows.mapIndexed { i, (r, minor) ->
            val merchant = MerchantCleaner.clean(r.description).let { MerchantNames.tidy(it) ?: it }
            ImportRow(
                index = i, date = r.date, description = r.description, merchant = merchant, amountMinor = minor,
                categoryId = categoryFor(merchant, minor > 0, cats), include = i !in dupes, duplicate = i in dupes,
            )
        }
    }

    /** The category learned for the merchant or usual for a known brand, if it has the right type, else "Other expense"/"Other income", else the first one. */
    suspend fun categoryFor(merchant: String, income: Boolean, cats: List<CategoryEntity>): Long? {
        val type = if (income) CategoryType.INCOME else CategoryType.EXPENSE
        transactions.suggestCategory(merchant)?.let { id -> if (cats.any { it.id == id && it.type == type }) return id }
        return fallbackCategory(income, cats)
    }

    fun fallbackCategory(income: Boolean, cats: List<CategoryEntity>): Long? {
        val type = if (income) CategoryType.INCOME else CategoryType.EXPENSE
        val ofType = cats.filter { it.type == type && !it.isArchived }
        return (ofType.firstOrNull { it.nameResKey == if (income) "other_income" else "other_expense" } ?: ofType.firstOrNull { it.parentId == null })?.id
    }

    /** Writes the ticked rows as one batch. Returns the batch id and how many rows were written. */
    suspend fun commit(
        fileName: String, templateId: String?, account: AccountEntity, rows: List<ImportRow>, reconciliation: ReconciliationResult,
    ): Pair<Long, Int> {
        val chosen = rows.filter { it.include }
        val base = prefs.prefs.first().baseCurrency ?: CurrencyCode(account.currency)
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(clock.withZone(zone))
        val currency = CurrencyCode(account.currency)
        return db.withTransaction {
            val batchId = dao.insertBatch(
                ImportBatchEntity(
                    fileName = fileName.take(120), templateId = templateId, accountId = account.id,
                    fromDate = DayKey.of(rows.minOf { it.date }), toDate = DayKey.of(rows.maxOf { it.date }),
                    rowsTotal = rows.size, rowsImported = 0, rowsSkipped = rows.size - chosen.size,
                    reconciliation = reconciliation, status = ImportStatus.DONE, createdAt = clock.millis(),
                ),
            )
            var written = 0
            for (r in chosen) {
                val input = TransactionInput(
                    type = if (r.amountMinor > 0) TransactionType.INCOME else TransactionType.EXPENSE,
                    amount = Money(kotlin.math.abs(r.amountMinor), currency), accountId = account.id,
                    categoryId = r.categoryId, merchant = r.merchant.takeIf { it.isNotBlank() }?.take(60),
                    note = r.description.takeIf { it != r.merchant }?.take(200),
                    date = r.date, time = LocalTime.NOON, source = TransactionSource.STATEMENT_IMPORT,
                )
                val built = TransactionBuilder.build(input, base, zone, now) as? BuildResult.Ok ?: continue
                transactions.save(built.entity.copy(importBatchId = batchId, source = TransactionSource.STATEMENT_IMPORT))
                written++
            }
            dao.setCounts(batchId, written, rows.size - written)
            batchId to written
        }
    }

    /** Hides every transaction of the batch (soft delete) and marks it undone. */
    suspend fun undo(batchId: Long) = db.withTransaction {
        dao.setBatchDeleted(batchId, true, clock.millis())
        dao.setStatus(batchId, ImportStatus.UNDONE)
    }

    companion object {
        const val MAX_BYTES = 20 * 1024 * 1024
    }
}
