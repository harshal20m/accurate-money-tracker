package com.androidwalesir.accuratemoneytracker.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import com.androidwalesir.accuratemoneytracker.ui.theme.expenseColor
import com.androidwalesir.accuratemoneytracker.ui.theme.incomeColor

/** App-wide snackbar host, provided by the main scaffold. */
val LocalSnackbar = staticCompositionLocalOf { SnackbarHostState() }

@Composable
fun TransactionTitle(row: TransactionRow): String {
    val tx = row.tx
    val category = row.categoryName?.let {
        categoryName(CategoryEntity(name = it, nameResKey = row.categoryNameKey, icon = "", color = 0, type = CategoryType.EXPENSE))
    }
    return tx.merchant ?: tx.note ?: when {
        row.personName != null && tx.lendBorrowId != null -> stringResource(R.string.loan_payment_with, row.personName)
        tx.type == TransactionType.TRANSFER -> stringResource(R.string.tx_transfer_to, row.toAccountName.orEmpty())
        else -> category ?: stringResource(R.string.tx_uncategorized)
    }
}

/** One transaction in a list: icon, title, account, amount coloured by direction. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TransactionItem(
    row: TransactionRow,
    baseCurrency: CurrencyCode?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** What a long press does, for screen readers. */
    longClickLabel: String = stringResource(R.string.action_duplicate),
    /** In an account's own list, a transfer is outgoing or incoming relative to that account. */
    perspectiveAccountId: Long? = null,
    /** Off in a project's own list, where every row would repeat its name. */
    showProject: Boolean = true,
    /** In lists that aren't grouped by day. */
    day: String? = null,
) {
    val tx = row.tx
    val f = LocalFormatting.current.money
    val title = TransactionTitle(row)
    val currency = CurrencyCode(tx.currency)
    val incomingTransfer = tx.type == TransactionType.TRANSFER && perspectiveAccountId != null && tx.toAccountId == perspectiveAccountId
    val shown = if (incomingTransfer && tx.toAmountMinor != null && row.toCurrency != null)
        Money(tx.toAmountMinor, CurrencyCode(row.toCurrency)) else Money(tx.amountMinor, currency)
    val sign = when {
        tx.type == TransactionType.INCOME || incomingTransfer -> 1
        tx.type == TransactionType.EXPENSE || (tx.type == TransactionType.TRANSFER && perspectiveAccountId != null) -> -1
        else -> 0
    }
    val color = when (sign) { 1 -> incomeColor(); -1 -> expenseColor(); else -> Color.Unspecified }
    val amountText = when (sign) { 1 -> "+" + f.format(shown); -1 -> "−" + f.format(shown); else -> f.format(shown) }
    val accountOnly = if (tx.type == TransactionType.TRANSFER) "${row.accountName} → ${row.toAccountName.orEmpty()}" else row.accountName
    // A small project marker so trip/event entries are recognisable in the normal lists.
    val place = row.projectName?.takeIf { showProject }?.let { "$accountOnly · ${row.projectIcon.orEmpty()} $it".replace("  ", " ") } ?: accountOnly
    // Whose money it is: the shares of a split bill all carry the bill's name.
    val person = row.personName?.takeIf { tx.lendBorrowId != null && (tx.note != null || tx.merchant != null) }
    val account = listOfNotNull(day, person?.let { stringResource(R.string.loan_payment_with, it) }, place).joinToString(" · ")
    val spoken = "$title, $account, ${if (sign < 0) "−" else ""}${f.formatSpoken(shown)}"

    ListItem(
        leadingContent = {
            IconBadge(
                when {
                    tx.type == TransactionType.TRANSFER -> "🔁"
                    tx.lendBorrowId != null && row.categoryIcon == null -> "🤝"
                    else -> row.categoryIcon ?: "🏷️"
                },
                row.categoryColor ?: 0xFF90A4AE.toInt(),
            )
        },
        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(account, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Text(amountText, color = color, style = MaterialTheme.typography.titleSmall)
                if (baseCurrency != null && currency != baseCurrency && tx.type != TransactionType.TRANSFER) {
                    Text(
                        tx.baseAmountMinor?.let { "≈ " + f.format(Money(it, baseCurrency)) } ?: stringResource(R.string.tx_unconverted),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        colors = rowColors(),
        modifier = modifier
            .testTag("tx_row")
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = longClickLabel.takeIf { onLongClick != null })
            .semantics(mergeDescendants = true) { contentDescription = spoken },
    )
}
