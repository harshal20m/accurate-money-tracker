package com.androidwalesir.accuratemoneytracker.ui.feature.home

import com.androidwalesir.accuratemoneytracker.ui.theme.LocalDesign
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.DayTotal
import com.androidwalesir.accuratemoneytracker.domain.CalendarMath
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.theme.incomeColor
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

@Composable
fun WeekdayHeader(firstDay: DayOfWeek, modifier: Modifier = Modifier) {
    val locale = LocalFormatting.current.locale
    val strip = LocalDesign.current?.strip
    Row(modifier.fillMaxWidth().then(if (strip != null) Modifier.background(strip, RoundedCornerShape(12.dp)).padding(vertical = 5.dp) else Modifier)) {
        CalendarMath.weekdays(firstDay).forEach { d ->
            Text(
                d.getDisplayName(TextStyle.SHORT_STANDALONE, locale),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).clearAndSetSemantics {},
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

/** Month grid; each cell shows the day's spending (base currency) with a heat tint. */
@Composable
fun MonthGrid(
    cells: List<LocalDate?>,
    totals: RangeTotals,
    base: CurrencyCode?,
    today: LocalDate,
    selected: LocalDate?,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val max = totals.maxExpense
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { date ->
                    Box(Modifier.weight(1f)) {
                        if (date != null) {
                            DayCell(date, totals.byDay[date], max, base, date == today, date == selected, 60.dp, false) { onDayClick(date) }
                        }
                    }
                }
            }
        }
    }
}

/** Week strip: taller cells that also show income. */
@Composable
fun WeekRow(
    start: LocalDate,
    totals: RangeTotals,
    base: CurrencyCode?,
    today: LocalDate,
    selected: LocalDate?,
    onDayClick: (LocalDate) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        (0L..6L).map { start.plusDays(it) }.forEach { date ->
            Box(Modifier.weight(1f)) {
                DayCell(date, totals.byDay[date], totals.maxExpense, base, date == today, date == selected, 84.dp, true) { onDayClick(date) }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    total: DayTotal?,
    max: Long,
    base: CurrencyCode?,
    isToday: Boolean,
    isSelected: Boolean,
    height: Dp,
    showIncome: Boolean,
    onClick: () -> Unit,
) {
    val f = LocalFormatting.current
    val scheme = MaterialTheme.colorScheme
    val expense = total?.expenseMinor ?: 0
    val level = CalendarMath.heatLevel(expense, max)
    val design = LocalDesign.current
    val bg = when {
        design != null -> when (level) { 0 -> design.cell; 1 -> design.heat1; 2, 3 -> design.heat2; else -> design.heat3 }
        level == 0 -> scheme.surfaceContainerLow
        else -> lerp(scheme.surfaceContainerHigh, scheme.primaryContainer, level / 4f)
    }
    val textColor = if (design != null && level >= 4) design.onHeat3 else if (level >= 3) scheme.onPrimaryContainer else scheme.onSurface
    val shape = RoundedCornerShape(12.dp)
    val dateText = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(f.locale).format(date)
    val spoken = buildString {
        append(dateText)
        if (base != null && expense > 0) append(", ").append(stringResource(R.string.cd_spent, f.money.formatSpoken(Money(expense, base))))
        if (base != null && (total?.incomeMinor ?: 0) > 0) append(", ").append(stringResource(R.string.cd_received, f.money.formatSpoken(Money(total!!.incomeMinor, base))))
        if ((total?.unconverted ?: 0) > 0) append(", ").append(stringResource(R.string.tx_unconverted))
    }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .clip(shape)
            .background(bg)
            .then(
                when {
                    isSelected -> Modifier.border(2.dp, scheme.onSurface, shape)
                    isToday -> Modifier.border(2.dp, scheme.primary, shape)
                    else -> Modifier
                }
            )
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = spoken; role = Role.Button }
            .testTag("day_${DayKey.of(date)}")
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            java.text.NumberFormat.getIntegerInstance(f.locale).format(date.dayOfMonth),
            style = MaterialTheme.typography.labelLarge,
            color = if (isToday && design == null) scheme.primary else textColor,
            fontWeight = if (isToday && design != null) androidx.compose.ui.text.font.FontWeight.Bold else null,
        )
        if (base != null && expense > 0) {
            Text(
                f.money.formatCompact(Money(expense, base)),
                style = MaterialTheme.typography.labelSmall,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        }
        if (showIncome && base != null && (total?.incomeMinor ?: 0) > 0) {
            Text(
                "+" + f.money.formatCompact(Money(total!!.incomeMinor, base)),
                style = MaterialTheme.typography.labelSmall,
                color = incomeColor(),
                maxLines = 1,
            )
        }
        // Markers: income (month view only; week view shows the amount) and entries without a rate.
        val incomeDot = !showIncome && (total?.incomeMinor ?: 0) > 0
        val unconvertedDot = (total?.unconverted ?: 0) > 0
        if (incomeDot || unconvertedDot) {
            Row {
                if (incomeDot) Text("•", style = MaterialTheme.typography.labelSmall, color = incomeColor())
                if (unconvertedDot) Text("•", style = MaterialTheme.typography.labelSmall, color = scheme.tertiary)
            }
        } else if (expense == 0L) {
            Box(Modifier.height(1.dp))
        }
    }
}
