package com.androidwalesir.accuratemoneytracker.ui.feature.home

import com.androidwalesir.accuratemoneytracker.ui.theme.sheetColor
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.data.db.dao.MonthTotal
import com.androidwalesir.accuratemoneytracker.domain.CalendarMath
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.MoneyStatTile
import com.androidwalesir.accuratemoneytracker.ui.theme.expenseColor
import com.androidwalesir.accuratemoneytracker.ui.theme.incomeColor
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

private val ROW = 68.dp

/**
 * A wheel of months, each with its number of entries and what was spent. The month in the middle is the chosen one:
 * while sliding, the figures above follow it, and the calendar behind moves there ([onMonth]) when the wheel rests.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthPickerSheet(shown: YearMonth, now: YearMonth, base: CurrencyCode, vm: CalendarViewModel, onMonth: (YearMonth) -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val start = remember { shown }
    val totals by remember { vm.months() }.collectAsState(null)
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    // Five rows where they fit, fewer on a phone held sideways.
    val wheel = minOf(ROW * 5, windowHeight * 0.45f).coerceAtLeast(ROW * 1.5f)
    ModalBottomSheet(containerColor = sheetColor(), onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.semantics { testTagsAsResourceId = true }.testTag("month_sheet").navigationBarsPadding().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val data = totals
            if (data == null) { Spacer(Modifier.height(wheel + 200.dp)); return@Column }
            val months = remember(data.keys) { CalendarMath.pickerMonths(data.keys, now, start) }
            Wheel(months, data, start, now, base, wheel, onMonth) { m -> onMonth(m); scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }
        }
    }
}

@Composable
private fun Wheel(
    months: List<YearMonth>, data: Map<YearMonth, MonthTotal>, start: YearMonth, now: YearMonth, base: CurrencyCode,
    height: androidx.compose.ui.unit.Dp, onMonth: (YearMonth) -> Unit, onPick: (YearMonth) -> Unit,
) {
    val list = androidx.compose.foundation.lazy.rememberLazyListState(months.indexOf(start).coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val center by remember(months) { derivedStateOf { (list.centerIndex() ?: months.indexOf(start)).coerceIn(months.indices) } }
    val report by rememberUpdatedState(onMonth)
    LaunchedEffect(months) { snapshotFlow { center }.drop(1).collectLatest { haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick) } }
    LaunchedEffect(months) { snapshotFlow { list.isScrollInProgress }.drop(1).filter { !it }.collect { report(months[center]) } }
    val most = remember(data) { data.values.maxOfOrNull { it.expenseMinor }?.coerceAtLeast(1) ?: 1 }

    Header(months[center], data, base)
    Box(Modifier.padding(top = 12.dp).height(height), contentAlignment = Alignment.Center) {
        // The place of the chosen month; the rows glide through it.
        Surface(Modifier.fillMaxWidth().height(ROW), RoundedCornerShape(24.dp), MaterialTheme.colorScheme.primaryContainer) {}
        LazyColumn(
            state = list,
            flingBehavior = rememberSnapFlingBehavior(list, SnapPosition.Center),
            contentPadding = PaddingValues(vertical = (height - ROW) / 2),
            modifier = Modifier.fillMaxWidth().height(height).testTag("month_wheel"),
        ) {
            itemsIndexed(months, key = { _, m -> m.toString() }) { i, m ->
                MonthRow(
                    m, data[m], base, most, isNow = m == now, chosen = i == center,
                    Modifier.graphicsLayer {
                        // Smaller and fainter the further from the middle, like the far side of a wheel.
                        val d = (abs(list.distanceFromCenter(i)) / size.height).coerceIn(0f, 2.5f)
                        val scale = 1f - 0.07f * d
                        scaleX = scale; scaleY = scale; alpha = 1f - 0.3f * d
                    }.clickable { if (i == center) onPick(m) else scope.launch { list.animateScrollToItem(i) } },
                )
            }
        }
    }
    Button(onClick = { onPick(months[center]) }, Modifier.padding(vertical = 16.dp).fillMaxWidth().testTag("month_open")) {
        Text(stringResource(R.string.month_open, months[center].label()))
    }
}

/** The chosen month with its figures; they slide the way the wheel turns. */
@Composable
private fun Header(month: YearMonth, data: Map<YearMonth, MonthTotal>, base: CurrencyCode) {
    val total = data[month]
    var last by rememberSaveable { mutableIntStateOf(month.key()) }
    val down = month.key() >= last
    LaunchedEffect(month) { last = month.key() }
    AnimatedContent(
        month,
        transitionSpec = {
            val way = if (down) 1 else -1
            (slideInVertically { it * way / 2 } + fadeIn()) togetherWith (slideOutVertically { -it * way / 2 } + fadeOut()) using SizeTransform(clip = false)
        },
        label = "month",
    ) { m ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(m.label(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.testTag("month_chosen"))
            Text(entries(data[m]?.count ?: 0), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MoneyStatTile("💸", stringResource(R.string.cal_spent), Money(total?.expenseMinor ?: 0, base), expenseColor(), Modifier.weight(1f))
        MoneyStatTile("💰", stringResource(R.string.cal_income), Money(total?.incomeMinor ?: 0, base), incomeColor(), Modifier.weight(1f))
    }
}

@Composable
private fun MonthRow(month: YearMonth, total: MonthTotal?, base: CurrencyCode, most: Long, isNow: Boolean, chosen: Boolean, modifier: Modifier) {
    val spent = total?.expenseMinor ?: 0
    val bar by animateFloatAsState((spent.toFloat() / most).coerceIn(0f, 1f), label = "bar")
    val color = if (chosen) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Column(
        modifier.fillMaxWidth().height(ROW).clip(RoundedCornerShape(24.dp)).padding(horizontal = 20.dp).semantics { selected = chosen }.testTag("month_${month.key()}"),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(month.label() + if (isNow) "  •" else "", style = MaterialTheme.typography.titleMedium, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium, color = color, maxLines = 1)
                Text(entries(total?.count ?: 0), style = MaterialTheme.typography.bodySmall, color = color.copy(alpha = 0.75f), maxLines = 1)
            }
            Text(
                if (total == null) "–" else LocalFormatting.current.money.format(Money(spent, base)),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = if (spent > 0) expenseColor() else color.copy(alpha = 0.6f), maxLines = 1,
            )
        }
        // How this month compares with the most expensive one.
        Box(Modifier.padding(top = 5.dp).fillMaxWidth(bar).height(3.dp).background(expenseColor().copy(alpha = 0.55f), CircleShape))
    }
}

@Composable
private fun entries(n: Int) = if (n == 0) stringResource(R.string.month_no_entries) else pluralStringResource(R.plurals.month_entries, n, n)

@Composable
private fun YearMonth.label(): String {
    val locale = LocalFormatting.current.locale
    return remember(this, locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(this) }
}

private fun YearMonth.key() = year * 100 + monthValue

/** Pixels from the middle of the list to the middle of item [index]; far away when it isn't on screen. */
private fun LazyListState.distanceFromCenter(index: Int): Float {
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return Float.MAX_VALUE
    return item.offset + item.size / 2f - (info.viewportStartOffset + info.viewportEndOffset) / 2f
}

private fun LazyListState.centerIndex(): Int? = layoutInfo.visibleItemsInfo.minByOrNull { abs(distanceFromCenter(it.index)) }?.index
