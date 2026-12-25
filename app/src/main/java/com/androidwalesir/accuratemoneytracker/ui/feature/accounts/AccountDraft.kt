package com.androidwalesir.accuratemoneytracker.ui.feature.accounts

import androidx.annotation.StringRes
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.AmountParser
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.money.MoneyFormatter
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType

/** Editable form state for an account; shared by onboarding and the account editor. */
data class AccountDraft(
    val id: Long = 0,
    val name: String = "",
    val type: AccountType = AccountType.CASH,
    val currency: CurrencyCode,
    val opening: String = "",
    val creditLimit: String = "",
    val statementDay: Int? = null,
    val dueDay: Int? = null,
    val institution: String = "",
    val last4: String = "",
    val linkedAccountId: Long? = null,
    val icon: String = defaultIcon(AccountType.CASH),
    val color: Int = 0xFF81C784.toInt(),
    val isArchived: Boolean = false,
    val createdAt: Long = 0,
) {
    val isCard get() = type == AccountType.CREDIT_CARD || type == AccountType.DEBIT_CARD

    fun withType(t: AccountType) = copy(
        type = t,
        icon = if (icon == defaultIcon(type)) defaultIcon(t) else icon,
    )

    /** The typed opening balance, 0 when empty, null while it can't be read. */
    fun openingMinor(decimalSeparator: Char): Long? = when (val r = AmountParser.parse(opening, currency, decimalSeparator)) {
        is AmountParser.Result.Ok -> r.money.minor
        is AmountParser.Result.Empty -> 0
        else -> null
    }

    sealed interface Validation {
        data class Ok(val entity: AccountEntity) : Validation
        data class Error(@StringRes val nameError: Int? = null, @StringRes val openingError: Int? = null, @StringRes val limitError: Int? = null) : Validation
    }

    fun validate(decimalSeparator: Char, fallbackName: String): Validation {
        val opening = AmountParser.parse(opening, currency, decimalSeparator)
        val limit = if (type == AccountType.CREDIT_CARD) AmountParser.parse(creditLimit, currency, decimalSeparator) else AmountParser.Result.Empty
        val openingErr = amountError(opening)
        val limitErr = amountError(limit) ?: (if (limit is AmountParser.Result.Ok && limit.money.isNegative) R.string.error_amount_invalid else null)
        if (openingErr != null || limitErr != null) return Validation.Error(openingError = openingErr, limitError = limitErr)
        val finalName = name.trim().ifEmpty { fallbackName.trim() }
        if (finalName.isEmpty()) return Validation.Error(nameError = R.string.error_name_required)
        return Validation.Ok(
            AccountEntity(
                id = id,
                name = finalName,
                type = type,
                currency = currency.code,
                institution = institution.trim().ifEmpty { null },
                last4 = last4.filter(Char::isDigit).takeLast(4).ifEmpty { null },
                openingBalanceMinor = (opening as? AmountParser.Result.Ok)?.money?.minor ?: 0,
                creditLimitMinor = (limit as? AmountParser.Result.Ok)?.money?.minor,
                statementDay = statementDay.takeIf { type == AccountType.CREDIT_CARD },
                dueDay = dueDay.takeIf { type == AccountType.CREDIT_CARD },
                linkedAccountId = linkedAccountId.takeIf { isCard },
                color = color,
                icon = icon.ifEmpty { defaultIcon(type) },
                isArchived = isArchived,
                createdAt = createdAt,
                updatedAt = 0,
            )
        )
    }

    companion object {
        fun defaultIcon(t: AccountType) = when (t) {
            AccountType.CASH -> "💵"
            AccountType.BANK -> "🏦"
            AccountType.CREDIT_CARD, AccountType.DEBIT_CARD -> "💳"
            AccountType.WALLET -> "👛"
            AccountType.OTHER -> "💼"
        }

        fun from(e: AccountEntity, f: MoneyFormatter): AccountDraft {
            val c = CurrencyCode(e.currency)
            return AccountDraft(
                id = e.id, name = e.name, type = e.type, currency = c,
                opening = if (e.openingBalanceMinor == 0L) "" else f.formatPlain(Money(e.openingBalanceMinor, c)),
                creditLimit = e.creditLimitMinor?.let { f.formatPlain(Money(it, c)) } ?: "",
                statementDay = e.statementDay, dueDay = e.dueDay,
                institution = e.institution.orEmpty(), last4 = e.last4.orEmpty(),
                linkedAccountId = e.linkedAccountId, icon = e.icon, color = e.color,
                isArchived = e.isArchived, createdAt = e.createdAt,
            )
        }

        private fun amountError(r: AmountParser.Result): Int? = when (r) {
            is AmountParser.Result.Invalid -> R.string.error_amount_invalid
            is AmountParser.Result.TooManyDecimals -> R.string.error_amount_decimals
            else -> null
        }
    }
}

@StringRes
fun AccountType.labelRes(): Int = when (this) {
    AccountType.BANK -> R.string.account_type_bank
    AccountType.CASH -> R.string.account_type_cash
    AccountType.CREDIT_CARD -> R.string.account_type_credit_card
    AccountType.DEBIT_CARD -> R.string.account_type_debit_card
    AccountType.WALLET -> R.string.account_type_wallet
    AccountType.OTHER -> R.string.account_type_other
}
