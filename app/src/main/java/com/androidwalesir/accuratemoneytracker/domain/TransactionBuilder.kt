package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionSource
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Everything the add sheet collects, already parsed. */
data class TransactionInput(
    val id: Long = 0,
    val type: TransactionType,
    /** In the source account's currency. */
    val amount: Money,
    val accountId: Long,
    val toAccountId: Long? = null,
    /** Amount that arrived in the destination account (transfers between currencies). */
    val toAmount: Money? = null,
    /** 1 unit of [amount]'s currency = this many base units; only for income/expense in a foreign account. */
    val rateToBase: BigDecimal? = null,
    val categoryId: Long? = null,
    val note: String? = null,
    val merchant: String? = null,
    val paymentMode: String? = null,
    val date: LocalDate,
    /** Time of day; kept on edit, "now" for new entries on today, noon for other days. */
    val time: LocalTime? = null,
    val source: TransactionSource = TransactionSource.MANUAL,
    val createdAt: Long = 0,
    val projectId: Long? = null,
    /** A loan payment: needs no category (it is not income or spending). */
    val lendBorrowId: Long? = null,
)

sealed interface BuildResult {
    data class Ok(val entity: TransactionEntity) : BuildResult
    enum class Error : BuildResult { AMOUNT_REQUIRED, ACCOUNT_REQUIRED, SAME_ACCOUNT, TO_AMOUNT_REQUIRED, CATEGORY_REQUIRED }
}

object TransactionBuilder {
    private const val RATE_SCALE = 8

    fun build(input: TransactionInput, base: CurrencyCode, zone: ZoneId, now: java.time.ZonedDateTime): BuildResult {
        val i = input
        if (i.amount.minor <= 0) return BuildResult.Error.AMOUNT_REQUIRED
        if (i.accountId == 0L) return BuildResult.Error.ACCOUNT_REQUIRED
        val transfer = i.type == TransactionType.TRANSFER
        if (!transfer && i.categoryId == null && i.lendBorrowId == null) return BuildResult.Error.CATEGORY_REQUIRED
        if (transfer) {
            if (i.toAccountId == null || i.toAccountId == 0L) return BuildResult.Error.ACCOUNT_REQUIRED
            if (i.toAccountId == i.accountId) return BuildResult.Error.SAME_ACCOUNT
        }
        val toAmount = when {
            !transfer -> null
            i.toAmount == null || i.toAmount.currency == i.amount.currency -> i.toAmount?.takeIf { it.minor > 0 }
            else -> i.toAmount.takeIf { it.minor > 0 } ?: return BuildResult.Error.TO_AMOUNT_REQUIRED
        }

        val time = i.time ?: if (i.date == now.toLocalDate()) now.toLocalTime().withNano(0) else LocalTime.NOON
        val dateTime = i.date.atTime(time).atZone(zone).toInstant().toEpochMilli()

        val fxRate: String?
        val baseAmount: Long?
        if (transfer) {
            fxRate = toAmount?.takeIf { it.currency != i.amount.currency }?.let {
                it.toMajor().divide(i.amount.toMajor(), RATE_SCALE, RoundingMode.HALF_EVEN).stripTrailingZeros().toPlainString()
            }
            baseAmount = when {
                i.amount.currency == base -> i.amount.minor
                toAmount?.currency == base -> toAmount.minor
                else -> null
            }
        } else if (i.amount.currency == base) {
            fxRate = null
            baseAmount = i.amount.minor
        } else {
            fxRate = i.rateToBase?.takeIf { it.signum() > 0 }?.stripTrailingZeros()?.toPlainString()
            baseAmount = i.rateToBase?.takeIf { it.signum() > 0 }?.let { i.amount.convert(it, base).minor }
        }

        return BuildResult.Ok(
            TransactionEntity(
                id = i.id,
                type = i.type,
                amountMinor = i.amount.minor,
                currency = i.amount.currency.code,
                accountId = i.accountId,
                toAccountId = if (transfer) i.toAccountId else null,
                toAmountMinor = toAmount?.minor,
                fxRate = fxRate,
                baseAmountMinor = baseAmount,
                categoryId = if (transfer) null else i.categoryId,
                projectId = if (transfer || i.lendBorrowId != null) null else i.projectId,
                lendBorrowId = if (transfer) null else i.lendBorrowId,
                note = i.note?.trim()?.ifEmpty { null },
                merchant = i.merchant?.trim()?.ifEmpty { null },
                paymentMode = i.paymentMode,
                dateTime = dateTime,
                zoneId = zone.id,
                localDate = DayKey.of(i.date),
                source = i.source,
                createdAt = i.createdAt,
                updatedAt = 0,
            )
        )
    }
}
