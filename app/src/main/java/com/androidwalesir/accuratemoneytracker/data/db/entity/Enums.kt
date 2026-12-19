package com.androidwalesir.accuratemoneytracker.data.db.entity

// Stored by name (Room's default for enums). Never rename a constant without a migration.

enum class AccountType { BANK, CASH, CREDIT_CARD, DEBIT_CARD, WALLET, OTHER }
enum class CategoryType { EXPENSE, INCOME }
enum class TransactionType { EXPENSE, INCOME, TRANSFER }
enum class TransactionSource { MANUAL, SMS, NOTIFICATION, STATEMENT_IMPORT, RECURRING }
enum class BudgetPeriod { WEEKLY, MONTHLY, CUSTOM }
enum class RecurringKind { SUBSCRIPTION, RENT, EMI, SALARY, OTHER }
enum class Frequency { DAILY, WEEKLY, MONTHLY, YEARLY }
enum class RecurringMode { AUTO_CREATE, REMIND }
enum class LendDirection { LENT, BORROWED }
enum class LendStatus { OPEN, PARTIAL, SETTLED }
enum class HabitRuleType { NO_SPEND_CATEGORY, MAX_PER_PERIOD, NO_SPEND_DAY, LOG_EVERY_DAY, MANUAL }
enum class HabitPeriod { DAY, WEEK }
enum class HabitEvaluation { AUTO, MANUAL }
enum class HabitResult { MET, MISSED, SKIPPED }
enum class ProjectType { TRIP, EVENT, HOME, OTHER }
enum class ProjectStatus { ACTIVE, COMPLETED, ARCHIVED }
/** Review state of a transaction found in a bank SMS or notification. */
enum class DetectionStatus { PENDING, ACCEPTED, REJECTED, DUPLICATE, MERGED, REMOVED }

/** Phase 6: statement import. */
enum class ReconciliationResult { OK, MISMATCH, UNKNOWN }
enum class ImportStatus { DONE, UNDONE }
