package com.androidwalesir.accuratemoneytracker.ui.feature.home

import com.androidwalesir.accuratemoneytracker.core.locale.localizedDate
import com.androidwalesir.accuratemoneytracker.ui.theme.LocalDesign
import com.androidwalesir.accuratemoneytracker.ui.theme.solidCard
import com.androidwalesir.accuratemoneytracker.ui.theme.sheetColor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.dropWhile
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SheetValue
import com.androidwalesir.accuratemoneytracker.ui.components.ToastHost
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.TransactionItem
import java.time.LocalDate
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaySheet(
    date: LocalDate,
    vm: CalendarViewModel,
    base: CurrencyCode?,
    onDismiss: () -> Unit,
    onOpenTx: (Long) -> Unit,
    onDuplicateTx: (Long) -> Unit,
    onDeleteTx: (Long) -> Unit,
    onAdd: () -> Unit,
) {
    // Opens once the day is read: entries arriving during the opening animation would make it jump.
    val read by remember(date) { vm.day(date) }.collectAsState(null)
    val rows = read ?: return
    val sheet = rememberModalBottomSheetState()
    // If the content resizes while the sheet is closing (a row was just deleted), Material cancels its closing
    // animation and never calls onDismissRequest, leaving an invisible window that swallows the next touch.
    LaunchedEffect(sheet) {
        snapshotFlow { sheet.currentValue }.dropWhile { it == SheetValue.Hidden }.first { it == SheetValue.Hidden }
        onDismiss()
    }
    ModalBottomSheet(containerColor = sheetColor(), onDismissRequest = onDismiss, sheetState = sheet, modifier = Modifier.testTag("day_sheet")) {
        Box(Modifier.semantics { testTagsAsResourceId = true }) {
            Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState())) {
                DayContent(
                    date, rows, base,
                    onOpenTx = { onDismiss(); onOpenTx(it) },
                    onDuplicateTx = { onDismiss(); onDuplicateTx(it) },
                    onDeleteTx = onDeleteTx,
                    onAdd = { onDismiss(); onAdd() },
                    inline = false,
                )
            }
            // The sheet is its own window above the app's toast host, so it shows its own, floating over the content.
            Box(Modifier.matchParentSize()) { ToastHost(Modifier.align(Alignment.TopCenter), inSheet = true) }
        }
    }
}

/** A day's transactions with totals; used in the day sheet and inline in week view. [read] is null until they're there. */
@Composable
fun DayContent(
    date: LocalDate,
    read: List<TransactionRow>?,
    base: CurrencyCode?,
    onOpenTx: (Long) -> Unit,
    onDuplicateTx: (Long) -> Unit,
    onDeleteTx: (Long) -> Unit,
    onAdd: () -> Unit,
    inline: Boolean,
) {
    val rows = read.orEmpty()
    val f = LocalFormatting.current
    // Loan payments move money but aren't spending or income, matching the calendar totals.
    val counted = rows.filter { it.tx.lendBorrowId == null }
    val expense = counted.filter { it.tx.type == TransactionType.EXPENSE }.sumOf { it.tx.baseAmountMinor ?: 0 }
    val income = counted.filter { it.tx.type == TransactionType.INCOME }.sumOf { it.tx.baseAmountMinor ?: 0 }

    Column(Modifier.fillMaxWidth().padding(vertical = if (inline) 8.dp else 0.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    localizedDate(FormatStyle.FULL, f.locale).format(date),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
                if (base != null && rows.isNotEmpty()) {
                    Text(
                        stringResource(R.string.day_totals, f.money.format(Money(expense, base)), f.money.format(Money(income, base))),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            FilledTonalButton(onClick = onAdd, modifier = Modifier.testTag("day_add")) {
                Icon(Icons.Filled.Add, null)
                Text(stringResource(R.string.day_add))
            }
        }
        if (read?.isEmpty() == true) {
            Text(
                stringResource(R.string.day_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
        rows.forEach { row -> key(row.tx.id) { SwipeableRow(row, base, onOpenTx, onDuplicateTx, onDeleteTx, onSheet = !inline) } }
        if (!inline) Box(Modifier.heightIn(min = 16.dp))
    }
}

/** Swipe either way to delete (with Undo in the snackbar); long-press to duplicate. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeableRow(
    row: TransactionRow,
    base: CurrencyCode?,
    onOpenTx: (Long) -> Unit,
    onDuplicateTx: (Long) -> Unit,
    onDeleteTx: (Long) -> Unit,
    perspectiveAccountId: Long? = null,
    onSheet: Boolean = false,
) {
    val state = rememberSwipeToDismissBoxState()
    // The colour of what the row lies on, solid, because it has to hide the red behind it.
    val ground = if (onSheet || LocalDesign.current != null) solidCard() else MaterialTheme.colorScheme.surface
    val deleteLabel = stringResource(R.string.action_delete)
    val duplicateLabel = stringResource(R.string.action_duplicate)
    SwipeToDismissBox(
        state = state,
        onDismiss = { if (it != SwipeToDismissBoxValue.Settled) onDeleteTx(row.tx.id) },
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 24.dp),
                contentAlignment = if (state.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.onErrorContainer) }
        },
        modifier = Modifier.semantics {
            customActions = listOf(
                CustomAccessibilityAction(deleteLabel) { onDeleteTx(row.tx.id); true },
                CustomAccessibilityAction(duplicateLabel) { onDuplicateTx(row.tx.id); true },
            )
        },
    ) {
        TransactionItem(
            row = row,
            baseCurrency = base,
            onClick = { onOpenTx(row.tx.id) },
            onLongClick = { onDuplicateTx(row.tx.id) },
            perspectiveAccountId = perspectiveAccountId,
            modifier = Modifier.background(ground),
        )
    }
}
