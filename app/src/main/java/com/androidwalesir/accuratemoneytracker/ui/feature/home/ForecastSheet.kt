package com.androidwalesir.accuratemoneytracker.ui.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.domain.Forecast
import com.androidwalesir.accuratemoneytracker.domain.Forecaster
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.GroupCard
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.RowIcon
import com.androidwalesir.accuratemoneytracker.ui.components.rowColors
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.SheetFrame
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.dayAndMonth
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit

/** Below the budget on the calendar: what the month will come to. */
@Composable
internal fun ForecastLine(f: Forecast, base: CurrencyCode, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(onClick, modifier.fillMaxWidth().testTag("forecast_line"), shape = RoundedCornerShape(18.dp), color = scheme.secondaryContainer, contentColor = scheme.onSecondaryContainer) {
        Row(Modifier.heightIn(min = 48.dp).padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("🔮", style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.forecast_line, LocalFormatting.current.money.formatWhole(Money(f.aboutMinor, base))), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
        }
    }
}

/** How [f] was worked out, and what it means for the budget of [limitMinor]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ForecastSheet(f: Forecast, base: CurrencyCode, limitMinor: Long?, categories: List<CategoryEntity>, onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val money = LocalFormatting.current.money
    fun whole(minor: Long) = money.formatWhole(Money(minor, base))
    val title = if (f.range.start.dayOfMonth == 1) stringResource(R.string.forecast_title, f.range.start.month.getDisplayName(TextStyle.FULL_STANDALONE, LocalFormatting.current.locale)) else stringResource(R.string.forecast_title_this)
    SheetFrame("forecast_sheet", "🔮 $title", onClose) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.forecast_about, whole(f.aboutMinor)), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("forecast_total"))
            if (f.lowMinor < f.highMinor) Text(stringResource(R.string.forecast_between, whole(f.lowMinor), whole(f.highMinor)), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        ForecastChart(f, limitMinor, limitMinor?.let { stringResource(R.string.forecast_budget, whole(it)) }, stringResource(R.string.cal_today))
        GroupCard(edge = 0.dp) {
            Part("💸", stringResource(R.string.forecast_spent), stringResource(R.string.forecast_until, dayAndMonth(f.today, LocalFormatting.current.locale)), money.format(Money(f.spentMinor, base)))
            if (f.bills.isNotEmpty()) {
                GroupDivider()
                val names = f.bills.map { b -> b.name.ifEmpty { categories.firstOrNull { it.id == b.categoryId }?.let { categoryName(it) } ?: stringResource(R.string.forecast_bill) } }.distinct()
                Part("🧾", stringResource(R.string.forecast_bills), names.joinToString(", "), money.format(Money(f.billsMinor, base)))
            }
            if (f.days > 0) {
                GroupDivider()
                Part("☕", stringResource(R.string.forecast_everyday), pluralStringResource(R.plurals.forecast_days, f.days, f.days, whole(f.perDayMinor)), money.format(Money(f.everydayMinor, base)))
            }
        }
        val last = f.lastMonthMinor?.let { stringResource(R.string.forecast_last, whole(Forecaster.round(it, 3))) }
        val over = limitMinor != null && f.aboutMinor > limitMinor
        val verdict = when {
            limitMinor == null -> null
            over -> stringResource(R.string.forecast_over, whole(f.aboutMinor - limitMinor))
            else -> stringResource(R.string.forecast_under, whole(limitMinor - f.aboutMinor))
        }
        // What helps is said only when it can still be done.
        val daily = if (over && f.days > 0) ((limitMinor - f.spentMinor - f.billsMinor) / f.days).takeIf { it > 0 }?.let { stringResource(R.string.forecast_daily, whole(Forecaster.round(it, 2))) } else null
        val words = listOfNotNull(verdict, daily, last)
        if (words.isNotEmpty()) Surface(
            shape = MaterialTheme.shapes.large, color = if (over) scheme.errorContainer else scheme.tertiaryContainer, contentColor = if (over) scheme.onErrorContainer else scheme.onTertiaryContainer,
            modifier = Modifier.fillMaxWidth().testTag("forecast_verdict"),
        ) { Text((if (limitMinor == null) "" else if (over) "⚠️ " else "✅ ") + words.joinToString(" "), Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyMedium) }
        Text(stringResource(R.string.forecast_note), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}

@Composable
private fun Part(icon: String, title: String, hint: String, amount: String) = ListItem(
    leadingContent = { RowIcon(icon) }, headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
    supportingContent = { Text(hint, maxLines = 2, overflow = TextOverflow.Ellipsis) }, trailingContent = { Text(amount, style = MaterialTheme.typography.titleSmall) }, colors = rowColors(),
)

/** Spent so far as a line, the days to come as dots with the likely range around them, and the budget. The words above say the same. */
@Composable
private fun ForecastChart(f: Forecast, limitMinor: Long?, budget: String?, today: String) {
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val label = MaterialTheme.typography.labelSmall.copy(color = scheme.onSurfaceVariant)
    val end = scheme.surfaceContainerLow
    Canvas(Modifier.fillMaxWidth().height(120.dp).clearAndSetSemantics {}) {
        val days = ChronoUnit.DAYS.between(f.range.start, f.range.endInclusive).toInt().coerceAtLeast(1)
        val edge = 8.dp.toPx()
        val top = maxOf(f.highMinor, f.totalMinor, limitMinor ?: 0, 1).toDouble() * 1.08
        fun x(day: Int) = edge + (size.width - 2 * edge) * day / days
        fun y(minor: Long) = (size.height - edge - (size.height - 2 * edge) * (minor / top)).toFloat()
        if (limitMinor != null && budget != null) {
            drawLine(scheme.outline, Offset(edge, y(limitMinor)), Offset(size.width - edge, y(limitMinor)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx())))
            val text = measurer.measure(AnnotatedString(budget), label)
            // Below its line, unless there is no room.
            val at = y(limitMinor) + 2.dp.toPx()
            drawText(text, topLeft = Offset(edge, if (at + text.size.height < size.height) at else y(limitMinor) - text.size.height))
        }
        val now = Offset(x(f.soFar.lastIndex.coerceAtLeast(0)), y(f.spentMinor))
        val then = Offset(x(days), y(f.totalMinor))
        drawPath(Path().apply { moveTo(now.x, now.y); lineTo(x(days), y(f.highMinor)); lineTo(x(days), y(f.lowMinor)); close() }, scheme.primary.copy(alpha = 0.2f))
        drawPath(Path().apply { f.soFar.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y(v)) else lineTo(x(i), y(v)) } }, scheme.primary, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(scheme.primary, now, then, 3.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(1f, 8.dp.toPx())))
        drawCircle(scheme.primary, 6.dp.toPx(), now)
        val text = measurer.measure(AnnotatedString(today), label)
        val under = now.y + 9.dp.toPx()
        drawText(text, topLeft = Offset((now.x - text.size.width / 2).coerceIn(0f, size.width - text.size.width), if (under + text.size.height <= size.height) under else now.y - 9.dp.toPx() - text.size.height))
        drawCircle(end, 6.dp.toPx(), then)
        drawCircle(scheme.primary, 6.dp.toPx(), then, style = Stroke(3.dp.toPx()))
    }
}
