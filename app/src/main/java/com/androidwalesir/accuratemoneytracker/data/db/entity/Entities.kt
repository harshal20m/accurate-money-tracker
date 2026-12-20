package com.androidwalesir.accuratemoneytracker.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * Money columns: *Minor (Long, minor units) + an ISO 4217 currency column. Never floating point.
 * Times: epoch millis UTC + zoneId. localDate: yyyyMMdd Int (see core.time.DayKey).
 * Exchange rates: decimal strings, maths done with BigDecimal.
 */

@Entity(
    tableName = "accounts",
    foreignKeys = [ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["linkedAccountId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("linkedAccountId")],
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: AccountType,
    val currency: String,
    val institution: String? = null,
    val last4: String? = null,
    val openingBalanceMinor: Long = 0,
    val creditLimitMinor: Long? = null,
    val statementDay: Int? = null,
    val dueDay: Int? = null,
    val linkedAccountId: Long? = null,
    val color: Int,
    val icon: String,
    val isArchived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long,
    val updatedAt: Long,
)

data class AccountWithBalance(
    @Embedded val account: AccountEntity,
    val balanceMinor: Long,
    val transactionCount: Int,
)

@Entity(
    tableName = "categories",
    foreignKeys = [ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["parentId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("parentId")],
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val parentId: Long? = null,
    val name: String,
    /** Key of a built-in translatable name; cleared when the user renames the category. */
    val nameResKey: String? = null,
    val icon: String,
    val color: Int,
    val type: CategoryType,
    val isArchived: Boolean = false,
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "projects",
    indices = [Index("status")],
)
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: ProjectType,
    val icon: String,
    val color: Int,
    val startDate: Int,
    val endDate: Int? = null,
    val budgetMinor: Long? = null,
    val budgetCurrency: String? = null,
    val excludeFromMonthlyStats: Boolean = false,
    val notes: String? = null,
    val status: ProjectStatus = ProjectStatus.ACTIVE,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "recurring_rules",
    foreignKeys = [
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("accountId"), Index("categoryId"), Index("nextDueLocalDate")],
)
data class RecurringRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: RecurringKind,
    val type: TransactionType,
    val amountMinor: Long,
    val currency: String,
    val accountId: Long,
    val categoryId: Long? = null,
    val note: String? = null,
    val merchant: String? = null,
    val frequency: Frequency,
    val interval: Int = 1,
    val dayOfPeriod: Int? = null,
    val startDate: Int,
    val endDate: Int? = null,
    val occurrencesLeft: Int? = null,
    val mode: RecurringMode,
    val nextDueLocalDate: Int,
    val isActive: Boolean = true,
)

@Entity(tableName = "people")
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String? = null,
    val note: String? = null,
)

@Entity(
    tableName = "lend_borrow",
    foreignKeys = [ForeignKey(entity = PersonEntity::class, parentColumns = ["id"], childColumns = ["personId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("personId")],
)
data class LendBorrowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personId: Long,
    val direction: LendDirection,
    val amountMinor: Long,
    val currency: String,
    val localDate: Int,
    val dueDate: Int? = null,
    val note: String? = null,
    val status: LendStatus = LendStatus.OPEN,
    /** The entry this came from when a bill was split. It is hidden while that entry is deleted, unless something was paid back. */
    val splitTxId: Long? = null,
    /** The user took the settled loan off the list. Its payments stay, as that money really moved; it's back when something is open again. */
    @ColumnInfo(defaultValue = "0") val isRemoved: Boolean = false,
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["toAccountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = ProjectEntity::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = RecurringRuleEntity::class, parentColumns = ["id"], childColumns = ["recurringRuleId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = LendBorrowEntity::class, parentColumns = ["id"], childColumns = ["lendBorrowId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [
        Index("localDate", "isDeleted"), Index("accountId"), Index("toAccountId"), Index("categoryId"),
        Index("projectId"), Index("importBatchId"), Index("recurringRuleId"), Index("lendBorrowId"),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TransactionType,
    /** Always positive; [type] gives the direction. */
    val amountMinor: Long,
    val currency: String,
    val accountId: Long,
    val toAccountId: Long? = null,
    val toAmountMinor: Long? = null,
    val fxRate: String? = null,
    /** Value in the base currency at entry time; null = not converted (never counted 1:1). */
    val baseAmountMinor: Long? = null,
    val categoryId: Long? = null,
    val projectId: Long? = null,
    val note: String? = null,
    val merchant: String? = null,
    val paymentMode: String? = null,
    val dateTime: Long,
    val zoneId: String,
    val localDate: Int,
    val attachmentUri: String? = null,
    val source: TransactionSource = TransactionSource.MANUAL,
    /** FK to import_batches is added with that table in Phase 6. */
    val importBatchId: Long? = null,
    val recurringRuleId: Long? = null,
    val lendBorrowId: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val isDeleted: Boolean = false,
)

@Entity(tableName = "tags", indices = [Index("name", unique = true)])
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Entity(
    tableName = "transaction_tags",
    primaryKeys = ["transactionId", "tagId"],
    foreignKeys = [
        ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transactionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TagEntity::class, parentColumns = ["id"], childColumns = ["tagId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("tagId")],
)
data class TransactionTagEntity(val transactionId: Long, val tagId: Long)

@Entity(
    tableName = "budgets",
    foreignKeys = [ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("categoryId")],
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** null = overall budget. Amount is in the base currency. */
    val categoryId: Long? = null,
    val amountMinor: Long,
    val period: BudgetPeriod,
    val customStart: Int? = null,
    val customEnd: Int? = null,
    val rollover: Boolean = false,
    /** Percentages, comma separated, e.g. "50,80,100". */
    val alertThresholds: String = "80,100",
    val isActive: Boolean = true,
)

@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val ruleType: HabitRuleType,
    val targetMinor: Long? = null,
    val currency: String? = null,
    val categoryId: Long? = null,
    val period: HabitPeriod = HabitPeriod.DAY,
    val evaluation: HabitEvaluation,
    val createdAt: Long,
    val isArchived: Boolean = false,
)

@Entity(
    tableName = "habit_checkins",
    primaryKeys = ["habitId", "localDate"],
    foreignKeys = [ForeignKey(entity = HabitEntity::class, parentColumns = ["id"], childColumns = ["habitId"], onDelete = ForeignKey.CASCADE)],
)
data class HabitCheckinEntity(val habitId: Long, val localDate: Int, val result: HabitResult)

@Entity(tableName = "exchange_rates", primaryKeys = ["base", "quote", "date"])
data class ExchangeRateEntity(
    val base: String,
    val quote: String,
    val date: Int,
    val rate: String,
    val source: String,
)

/** Learned from the user's own edits; used by the rules engine for auto-categorisation. */
@Entity(
    tableName = "merchant_rules",
    foreignKeys = [ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("categoryId")],
)
data class MerchantRuleEntity(
    @PrimaryKey val merchantKey: String,
    val categoryId: Long,
    val hits: Int = 1,
    val updatedAt: Long,
)

/**
 * A transaction found in a bank SMS or app notification, waiting for the user (added in DB v2).
 * Only the parsed fields and a hash of the text are kept, never the message itself.
 */
@Entity(
    tableName = "detected_transactions",
    foreignKeys = [
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["toAccountId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = ProjectEntity::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transactionId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [
        Index(value = ["textHash"], unique = true), Index("status"), Index("accountId"), Index("toAccountId"),
        Index("categoryId"), Index("projectId"), Index("transactionId"),
    ],
)
data class DetectedTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** SMS or NOTIFICATION. */
    val source: TransactionSource,
    val textHash: String,
    /** SMS sender id or the notifying app's package. */
    val sender: String?,
    /** EXPENSE, INCOME, or TRANSFER for an ATM withdrawal into the cash account. */
    val type: TransactionType,
    val amountMinor: Long,
    val currency: String,
    val last4: String? = null,
    val merchant: String? = null,
    val paymentMode: String? = null,
    /** Set only when the account was recognised (card/account digits, or the only one in that currency). */
    val accountId: Long? = null,
    val toAccountId: Long? = null,
    val categoryId: Long? = null,
    val projectId: Long? = null,
    val confidence: Int,
    val status: DetectionStatus = DetectionStatus.PENDING,
    /** For DUPLICATE: the existing entry it seems to repeat. */
    val duplicateOfTxId: Long? = null,
    /** For ACCEPTED: the transaction that was created. */
    val transactionId: Long? = null,
    val receivedAt: Long,
    val zoneId: String,
    val localDate: Int,
    val handledAt: Long? = null,
    /** UPI/IMPS reference number, when the message has one. */
    val refNo: String? = null,
    /** For MERGED: the item this message reports again (an app's alert about a payment the SMS already told). */
    val mergedInto: Long? = null,
    /**
     * The message itself, so "Fix with AI" can read it again. Kept only while the item waits (wiped within
     * a day of adding or ignoring it), never in backups, never sent to a cloud provider.
     */
    val rawText: String? = null,
)

/**
 * One statement import (DB v3). Its transactions carry [TransactionEntity.importBatchId], so the whole
 * import can be undone at once.
 */
@Entity(
    tableName = "import_batches",
    foreignKeys = [ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("accountId")],
)
data class ImportBatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    /** Built-in template id, "user:<id>" for a saved mapping, or null for a one-off mapping. */
    val templateId: String?,
    val accountId: Long?,
    val fromDate: Int,
    val toDate: Int,
    val rowsTotal: Int,
    val rowsImported: Int,
    val rowsSkipped: Int,
    val reconciliation: ReconciliationResult,
    val status: ImportStatus = ImportStatus.DONE,
    val createdAt: Long,
)

/** A column mapping the user saved for a statement layout (DB v3). Built-in templates are asset JSON. */
@Entity(tableName = "import_templates")
data class ImportTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** The template as JSON (importer.StatementTemplate). */
    val definition: String,
    val createdAt: Long,
    val updatedAt: Long,
)
