package com.androidwalesir.accuratemoneytracker.ui.feature.accounts

import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.MonthDaySheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.ui.components.ColorPicker
import com.androidwalesir.accuratemoneytracker.ui.components.CurrencyPickerDialog
import com.androidwalesir.accuratemoneytracker.ui.components.EmojiField
import com.androidwalesir.accuratemoneytracker.ui.components.OptionDialog
import com.androidwalesir.accuratemoneytracker.ui.components.SectionHeader
import com.androidwalesir.accuratemoneytracker.ui.components.ValueRow
import com.androidwalesir.accuratemoneytracker.ui.uiLocale

data class AccountFormErrors(val name: Int? = null, val opening: Int? = null, val limit: Int? = null)

@Composable
fun AccountForm(
    draft: AccountDraft,
    onChange: (AccountDraft) -> Unit,
    errors: AccountFormErrors,
    suggestedCurrencies: List<CurrencyCode>,
    linkableAccounts: List<AccountEntity>,
    modifier: Modifier = Modifier,
    namePlaceholder: String? = null,
    /** What the entries of an existing account add up to; null while it has none. */
    entriesMinor: Long? = null,
) {
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val locale = uiLocale()
    val exact = LocalFormatting.current.exact

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = draft.name,
            onValueChange = { onChange(draft.copy(name = it)) },
            label = { Text(stringResource(R.string.field_name)) },
            placeholder = namePlaceholder?.let { { Text(it) } },
            isError = errors.name != null,
            supportingText = errors.name?.let { { Text(stringResource(it)) } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        ValueRow(stringResource(R.string.field_type), stringResource(draft.type.labelRes()), { dialog = "type" })
        ValueRow(
            stringResource(R.string.field_currency),
            "${draft.currency.code} · ${draft.currency.displayName(locale)}",
            { dialog = "currency" },
            enabled = draft.id == 0L, // currency is fixed once an account exists, to keep history consistent
        )
        OutlinedTextField(
            value = draft.opening,
            onValueChange = { onChange(draft.copy(opening = it)) },
            label = { Text(stringResource(if (draft.type == AccountType.CREDIT_CARD) R.string.field_opening_balance_card else R.string.field_opening_balance)) },
            suffix = { Text(draft.currency.code) },
            isError = errors.opening != null,
            supportingText = {
                Text(
                    when {
                        errors.opening != null -> stringResource(errors.opening)
                        entriesMinor == null -> stringResource(R.string.field_opening_balance_hint)
                        else -> stringResource(R.string.field_opening_balance_before, draft.openingMinor(exact.decimalSeparator)?.let { exact.format(Money(it + entriesMinor, draft.currency)) } ?: "–")
                    }
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = if (draft.currency.minorUnits == 0) KeyboardType.Number else KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        if (draft.type == AccountType.CREDIT_CARD) {
            OutlinedTextField(
                value = draft.creditLimit,
                onValueChange = { onChange(draft.copy(creditLimit = it)) },
                label = { Text(stringResource(R.string.field_credit_limit)) },
                suffix = { Text(draft.currency.code) },
                isError = errors.limit != null,
                supportingText = errors.limit?.let { { Text(stringResource(it)) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            ValueRow(stringResource(R.string.field_statement_day), draft.statementDay?.toString() ?: stringResource(R.string.value_not_set), { dialog = "statement" })
            ValueRow(stringResource(R.string.field_due_day), draft.dueDay?.toString() ?: stringResource(R.string.value_not_set), { dialog = "due" })
        }

        if (draft.type != AccountType.CASH) {
            OutlinedTextField(
                value = draft.institution,
                onValueChange = { onChange(draft.copy(institution = it)) },
                label = { Text(stringResource(R.string.field_institution)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (draft.isCard || draft.type == AccountType.BANK) {
            OutlinedTextField(
                value = draft.last4,
                onValueChange = { v -> onChange(draft.copy(last4 = v.filter(Char::isDigit).take(4))) },
                label = { Text(stringResource(R.string.field_last4)) },
                supportingText = { Text(stringResource(R.string.field_last4_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (draft.isCard) {
            val linked = linkableAccounts.firstOrNull { it.id == draft.linkedAccountId }
            ValueRow(stringResource(R.string.field_linked_account), linked?.name ?: stringResource(R.string.value_none), { dialog = "linked" })
        }

        SectionHeader(stringResource(R.string.section_appearance))
        EmojiField(draft.icon, { onChange(draft.copy(icon = it)) })
        ColorPicker(draft.color, { onChange(draft.copy(color = it)) })
    }

    when (dialog) {
        "type" -> OptionDialog(
            stringResource(R.string.field_type), AccountType.entries, draft.type, { stringResource(it.labelRes()) },
            { onChange(draft.withType(it)) }, { dialog = null },
        )
        "currency" -> CurrencyPickerDialog(draft.currency, suggestedCurrencies, { onChange(draft.copy(currency = it)) }, { dialog = null })
        "statement", "due" -> {
            val isStatement = dialog == "statement"
            MonthDaySheet(
                stringResource(if (isStatement) R.string.field_statement_day else R.string.field_due_day), 31, if (isStatement) draft.statementDay else draft.dueDay,
                { onChange(if (isStatement) draft.copy(statementDay = it) else draft.copy(dueDay = it)) }, { dialog = null },
                emoji = "💳", none = stringResource(R.string.value_not_set),
            )
        }
        "linked" -> OptionDialog(
            stringResource(R.string.field_linked_account),
            listOf<AccountEntity?>(null) + linkableAccounts.filter { it.id != draft.id && it.type == AccountType.BANK },
            linkableAccounts.firstOrNull { it.id == draft.linkedAccountId },
            { it?.name ?: stringResource(R.string.value_none) },
            { onChange(draft.copy(linkedAccountId = it?.id)) },
            { dialog = null },
        )
    }
}
