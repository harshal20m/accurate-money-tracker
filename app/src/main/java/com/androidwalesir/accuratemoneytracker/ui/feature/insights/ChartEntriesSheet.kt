package com.androidwalesir.accuratemoneytracker.ui.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.locale.localizedDate
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.domain.ChartSlice
import com.androidwalesir.accuratemoneytracker.domain.ChartSlice.Part
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.MoneyText
import com.androidwalesir.accuratemoneytracker.ui.components.ToastHost
import com.androidwalesir.accuratemoneytracker.ui.components.TransactionItem
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.dateLabel
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.paymentModeLabel
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import com.androidwalesir.accuratemoneytracker.ui.theme.expenseColor
import com.androidwalesir.accuratemoneytracker.ui.theme.incomeColor
import com.androidwalesir.accuratemoneytracker.ui.theme.sheetColor
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first

/** The entries behind the tapped piece of a chart. It stays open under the add sheet, so several can be put right one after the other. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartEntriesSheet(e: ChartEntries, s: InsightsUi, vm: InsightsViewModel, onOpenTx: (Long) -> Unit) {
    val currency = s.currency ?: return
    val slice = e.slice
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // As in DaySheet: a list that changes while the sheet is closing would leave an invisible window behind.
    LaunchedEffect(state) {
        snapshotFlow { state.currentValue }.dropWhile { it == SheetValue.Hidden }.first { it == SheetValue.Hidden }
        vm.close()
    }
    ModalBottomSheet(containerColor = sheetColor(), onDismissRequest = vm::close, sheetState = state, modifier = Modifier.testTag("slice_sheet")) {
        Box(Modifier.semantics { testTagsAsResourceId = true }) {
            LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding()) {
                item {
                    Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(sliceTitle(slice, s), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
                                Text(
                                    listOfNotNull(dates(slice), pluralStringResource(R.plurals.totals_count, e.count, e.count)).joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            MoneyText(
                                Money(e.sumMinor, currency), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (slice.type == TransactionType.INCOME) incomeColor() else expenseColor(),
                            )
                        }
                        // The six months have two bars each.
                        if (e.both) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (t in listOf(TransactionType.EXPENSE, TransactionType.INCOME)) FilterChip(
                                slice.type == t, { vm.open(slice.copy(type = t), both = true) },
                                { Text(stringResource(if (t == TransactionType.INCOME) R.string.cal_income else R.string.cal_spent)) }, Modifier.testTag("slice_${t.name}"),
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(!e.biggest, { vm.sort(false) }, { Text(stringResource(R.string.slice_newest)) }, Modifier.testTag("slice_newest"))
                            FilterChip(e.biggest, { vm.sort(true) }, { Text(stringResource(R.string.slice_biggest)) }, Modifier.testTag("slice_biggest"))
                        }
                    }
                }
                if (e.rows.isEmpty()) item {
                    Text(stringResource(R.string.slice_empty), Modifier.padding(24.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(e.rows, key = { it.tx.id }) { row ->
                    TransactionItem(
                        row, currency, onClick = { onOpenTx(row.tx.id) }, modifier = Modifier.padding(horizontal = 8.dp).testTag("slice_row"),
                        day = if (slice.part == Part.Bar(month = false)) null else dateLabel(DayKey.toDate(row.tx.localDate)),
                    )
                }
                if (e.rows.size < e.count) item {
                    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.totals_showing, e.rows.size, e.count), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FilledTonalButton(onClick = vm::more, modifier = Modifier.padding(top = 8.dp).testTag("slice_more")) {
                            Text(stringResource(R.string.totals_load_more, minOf(InsightsViewModel.PAGE, e.count - e.rows.size)))
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
            Box(Modifier.matchParentSize()) { ToastHost(Modifier.align(Alignment.TopCenter), inSheet = true) }
        }
    }
}

@Composable
private fun sliceTitle(slice: ChartSlice, s: InsightsUi): String {
    val locale = LocalFormatting.current.locale
    return when (val p = slice.part) {
        Part.All -> if (slice.type == TransactionType.INCOME) "💰 " + stringResource(R.string.cal_income) else "💸 " + stringResource(R.string.cal_spent)
        is Part.Category -> p.id?.let { s.categories[it] }?.let { "${it.icon} ${categoryName(it)}" } ?: stringResource(R.string.tx_uncategorized)
        is Part.OtherThan -> stringResource(R.string.insights_other)
        is Part.Account -> s.accounts[p.id]?.let { "${it.icon} ${it.name}" } ?: "?"
        is Part.PaidWith -> p.mode?.let { paymentModeLabel(it) } ?: stringResource(R.string.insights_not_set)
        is Part.Shop -> "🏪 " + p.name
        is Part.Weekday -> "📆 " + p.day.getDisplayName(TextStyle.FULL_STANDALONE, locale)
        is Part.Bar -> "📅 " + if (p.month) slice.range.endInclusive.month.getDisplayName(TextStyle.FULL_STANDALONE, locale) + " " + slice.range.endInclusive.year else dateLabel(slice.range.start)
    }
}

/** Null for a single day or a whole month, which is the title already. */
@Composable
private fun dates(slice: ChartSlice): String? {
    val wholeMonth = slice.range.start.dayOfMonth == 1 && slice.range.endInclusive == slice.range.start.with(TemporalAdjusters.lastDayOfMonth())
    if (slice.part == Part.Bar(month = false) || slice.part == Part.Bar(month = true) && wholeMonth) return null
    val f = localizedDate(FormatStyle.MEDIUM, LocalFormatting.current.locale)
    return f.format(slice.range.start) + " – " + f.format(slice.range.endInclusive)
}

/** What the sheet shows of a [slice]: its sum and number are those of all entries, [rows] only the first ones. */
data class ChartEntries(
    val slice: ChartSlice, val biggest: Boolean, val both: Boolean, val sumMinor: Long, val count: Int,
    val rows: List<com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow>,
)
