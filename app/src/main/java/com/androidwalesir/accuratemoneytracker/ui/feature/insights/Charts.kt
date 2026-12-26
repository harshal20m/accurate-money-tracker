package com.androidwalesir.accuratemoneytracker.ui.feature.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.domain.InsightsCalculator
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.CartesianMeasuringContext
import com.patrykandpatrick.vico.compose.cartesian.axis.Axis
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.columnSeries
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerController
import com.patrykandpatrick.vico.compose.cartesian.marker.Interaction
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.ProvideVicoTheme
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.m3.common.rememberM3VicoTheme
import java.math.BigDecimal
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Vico column chart of money values (one or more series, grouped). Values are minor units in [currency];
 * the y axis uses compact locale-aware money labels. [spoken] describes the chart for TalkBack.
 */
@Composable
fun MoneyColumnChart(
    series: List<List<Long>>,
    colors: List<Color>,
    currency: CurrencyCode,
    xLabel: (Int) -> String,
    spoken: String,
    modifier: Modifier = Modifier,
    /** A tap on or near the bars at this place. */
    onTap: ((Int) -> Unit)? = null,
) {
    if (series.isEmpty() || series.all { it.isEmpty() }) return
    val f = LocalFormatting.current.money
    val producer = remember { CartesianChartModelProducer() }
    val scale = BigDecimal.TEN.pow(currency.minorUnits)
    LaunchedEffect(series, currency) {
        producer.runTransaction {
            columnSeries { series.forEach { s -> series(s.map { BigDecimal.valueOf(it).divide(scale).toDouble() }) } }
        }
    }
    val yFormatter = remember(currency, f) {
        object : CartesianValueFormatter {
            override fun format(context: CartesianMeasuringContext, value: Double, verticalAxisPosition: Axis.Position.Vertical?): CharSequence =
                f.formatCompact(Money.ofMajor(BigDecimal.valueOf(value), currency))
        }
    }
    val xFormatter = remember(xLabel) {
        object : CartesianValueFormatter {
            override fun format(context: CartesianMeasuringContext, value: Double, verticalAxisPosition: Axis.Position.Vertical?): CharSequence =
                xLabel(value.toInt())
        }
    }
    val columns = colors.map { c -> rememberLineComponent(fill = Fill(c), thickness = 10.dp, shape = RoundedCornerShape(4.dp)) }
    val tapped by rememberUpdatedState(onTap)
    val taps = remember { TapsOnly { tapped?.invoke(it) } }
    ProvideVicoTheme(rememberM3VicoTheme()) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberColumnCartesianLayer(ColumnCartesianLayer.ColumnProvider.series(columns)),
                startAxis = VerticalAxis.rememberStart(valueFormatter = yFormatter),
                bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = xFormatter),
                marker = NoMarker.takeIf { onTap != null },
                markerController = taps,
            ),
            modelProducer = producer,
            modifier = modifier.fillMaxWidth().height(200.dp).clearAndSetSemantics { contentDescription = spoken },
        )
    }
}

/** Vico only looks for the bar under a finger when there's a marker to show; this one is never shown. */
private object NoMarker : CartesianMarker

private class TapsOnly(private val onTap: (Int) -> Unit) : CartesianMarkerController {
    override val acceptsLongPress = false
    override fun shouldAcceptInteraction(interaction: Interaction, targets: List<CartesianMarker.Target>): Boolean {
        if (interaction is Interaction.Tap) targets.firstOrNull()?.let { onTap(it.x.roundToInt()) }
        return false
    }
    override fun shouldShowMarker(interaction: Interaction, targets: List<CartesianMarker.Target>) = false
}

/** Which of [values] lies under a tap [dx], [dy] from the middle of a ring drawn clockwise from the top. */
internal fun donutPart(dx: Float, dy: Float, values: List<Long>): Int? {
    val total = values.sum()
    if (total <= 0) return null
    val turn = ((Math.toDegrees(atan2(dy, dx).toDouble()) + 90 + 360) % 360) / 360 * total
    var end = 0L
    return values.indexOfFirst { end += it; turn < end }.takeIf { it >= 0 }
}

/** Donut of shares, drawn directly (Vico has no pie chart). [onTap] gets the tapped part; the rows below say the same to screen readers. */
@Composable
fun Donut(values: List<Long>, colors: List<Color>, modifier: Modifier = Modifier, onTap: (Int) -> Unit = {}, center: @Composable () -> Unit = {}) {
    val total = values.sum().toFloat()
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(modifier, contentAlignment = Alignment.Center) {
        val tapped by rememberUpdatedState(onTap)
        Canvas(
            Modifier.size(160.dp).pointerInput(values) {
                detectTapGestures { at ->
                    val dx = at.x - size.width / 2f
                    val dy = at.y - size.height / 2f
                    // The ring and a little beside it, not the hole with the total.
                    if (hypot(dx, dy) in size.width * 0.28f..size.width * 0.55f) donutPart(dx, dy, values)?.let { tapped(it) }
                }
            },
        ) {
            val stroke = 28.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            if (total <= 0f) {
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                return@Canvas
            }
            var start = -90f
            values.forEachIndexed { i, v ->
                val sweep = v / total * 360f
                // Small gap between segments, never more than the segment itself.
                val gap = if (values.size > 1) minOf(1.5f, sweep / 3) else 0f
                drawArc(colors[i % colors.size], start + gap / 2, sweep - gap, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
                start += sweep
            }
        }
        center()
    }
}

/** A legend/ranking row: colour dot, label, amount, share bar. */
@Composable
fun ShareRow(label: String, minor: Long, total: Long, currency: CurrencyCode, color: Color, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val f = LocalFormatting.current.money
    val money = Money(minor, currency)
    val share = if (total > 0) minor.toFloat() / total else 0f
    val percent = InsightsCalculator.share(minor, total)
    Column(
        modifier.fillMaxWidth()
            .then(if (onClick == null) Modifier else Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = stringResource(R.string.slice_open), onClick = onClick).heightIn(min = 48.dp))
            .padding(vertical = if (onClick == null) 4.dp else 8.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$label, ${f.formatSpoken(money)}, $percent" },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Text(label, Modifier.weight(1f).padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Text(percent, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 8.dp))
            Text(f.format(money), style = MaterialTheme.typography.bodyMedium)
            if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LinearProgressIndicator(
            progress = { share },
            color = color,
            drawStopIndicator = {},
            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = if (onClick == null) 0.dp else 18.dp, top = 4.dp).height(4.dp),
        )
    }
}

/** Seven tinted cells: spend per weekday. */
@Composable
fun WeekdayHeat(labels: List<String>, values: List<Long>, currency: CurrencyCode, spokenDays: List<String>, onTap: (Int) -> Unit = {}) {
    val f = LocalFormatting.current.money
    val max = values.maxOrNull()?.takeIf { it > 0 } ?: 1
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        values.forEachIndexed { i, v ->
            val level = v.toFloat() / max
            val money = Money(v, currency)
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                    .background(if (v == 0L) scheme.surfaceContainerLow else lerp(scheme.surfaceContainerHigh, scheme.primary, 0.15f + 0.7f * level))
                    .clickable(enabled = v > 0, onClickLabel = stringResource(R.string.slice_open)) { onTap(i) }
                    .padding(vertical = 8.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "${spokenDays[i]}, ${f.formatSpoken(money)}" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val onColor = if (level > 0.6f) scheme.onPrimary else scheme.onSurface
                Text(labels[i], style = MaterialTheme.typography.labelMedium, color = onColor)
                Text(f.formatCompact(money), style = MaterialTheme.typography.labelSmall, color = onColor, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}

/** A palette for categories without their own colour, and for ranked lists. */
fun chartPalette(primary: Color, secondary: Color, tertiary: Color): List<Color> = listOf(
    primary, tertiary, secondary,
    Color(0xFFE57373), Color(0xFF64B5F6), Color(0xFFFFB74D), Color(0xFF81C784), Color(0xFFBA68C8), Color(0xFF90A4AE),
)
