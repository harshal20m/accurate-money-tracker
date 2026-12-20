package com.androidwalesir.accuratemoneytracker.ui.tour

import com.androidwalesir.accuratemoneytracker.BuildConfig
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ui.navigation.LocalNavBarSpace
import kotlinx.coroutines.delay

/** Things on the screens the tour can point at; mark them with [tourTarget]. */
enum class TourTarget { TOTALS, CALENDAR, ADD, TELL_AI, NAV, ACCOUNTS, INSIGHTS, REVIEW, TOOLS, SETTINGS }

enum class TourTab { HOME, ACCOUNTS, INSIGHTS, MORE }

/** The tour, in order. A step without a target (or whose target isn't on this device) shows its card in the middle. */
enum class TourStep(val tab: TourTab, val target: TourTarget?, @param:StringRes val title: Int, @param:StringRes val text: Int) {
    WELCOME(TourTab.HOME, null, R.string.tour_welcome, R.string.tour_welcome_text),
    TOTALS(TourTab.HOME, TourTarget.TOTALS, R.string.tour_totals, R.string.tour_totals_text),
    CALENDAR(TourTab.HOME, TourTarget.CALENDAR, R.string.tour_calendar, R.string.tour_calendar_text),
    ADD(TourTab.HOME, TourTarget.ADD, R.string.tour_add, R.string.tour_add_text),
    TELL_AI(TourTab.HOME, TourTarget.TELL_AI, R.string.tour_ai, R.string.tour_ai_text),
    NAV(TourTab.HOME, TourTarget.NAV, R.string.tour_nav, R.string.tour_nav_text),
    ACCOUNTS(TourTab.ACCOUNTS, TourTarget.ACCOUNTS, R.string.tour_accounts, R.string.tour_accounts_text),
    INSIGHTS(TourTab.INSIGHTS, TourTarget.INSIGHTS, R.string.tour_insights, R.string.tour_insights_text),
    REVIEW(TourTab.MORE, TourTarget.REVIEW, R.string.tour_review, R.string.tour_review_text),
    TOOLS(TourTab.MORE, TourTarget.TOOLS, R.string.tour_tools, R.string.tour_tools_text),
    SETTINGS(TourTab.MORE, TourTarget.SETTINGS, R.string.tour_settings, R.string.tour_settings_text),
    DONE(TourTab.HOME, null, R.string.tour_done, R.string.tour_done_text);

    companion object {
        /** Without the review inbox where the app can't read bank messages. */
        val available: List<TourStep> = entries.filter { it != REVIEW || BuildConfig.DETECTION }
    }
}

class TourState {
    var step by mutableStateOf<TourStep?>(null)
    /** Read every frame by the overlay, so it follows screen changes and scrolling; not observable on purpose. */
    internal val places = HashMap<TourTarget, LayoutCoordinates>()

    fun start() { step = TourStep.available.first() }
}

val LocalTour = staticCompositionLocalOf { TourState() }

/** Lets the tour highlight this element, and scrolls it into view when its turn comes. */
@Composable
fun Modifier.tourTarget(target: TourTarget): Modifier {
    val tour = LocalTour.current
    val requester = remember { BringIntoViewRequester() }
    val active = tour.step?.target == target
    // Room for the floating bar, which would cover a target at the end of a list.
    val bar = with(LocalDensity.current) { (LocalNavBarSpace.current + 16.dp).toPx() }
    LaunchedEffect(active) {
        if (active) {
            delay(400) // the screen change comes first
            val size = tour.places[target]?.takeIf { it.isAttached }?.size ?: return@LaunchedEffect
            runCatching { requester.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + bar)) }
        }
    }
    return bringIntoViewRequester(requester).onGloballyPositioned { tour.places[target] = it }
}

/** Dims the app except for the current target and explains it. Covers everything, so nothing else can be tapped. */
@Composable
fun TourOverlay(tour: TourState, onEnd: () -> Unit) {
    val step = tour.step ?: return
    val steps = TourStep.available
    val at = steps.indexOf(step)
    var rect by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(step) {
        while (true) withInfiniteAnimationFrameNanos {
            val r = step.target?.let { tour.places[it] }?.takeIf { it.isAttached }?.boundsInRoot()?.takeIf { it.width > 1f && it.height > 1f }
            if (r != rect) rect = r
        }
    }
    DisposableEffect(Unit) { onDispose { tour.step = null } }
    BackHandler { if (at > 0) tour.step = steps[at - 1] else onEnd() }

    val hole = remember { Animatable(Rect.Zero, Rect.VectorConverter) }
    LaunchedEffect(rect) {
        val r = rect ?: return@LaunchedEffect
        if (hole.value == Rect.Zero) hole.snapTo(r) else hole.animateTo(r, spring(0.8f, 380f))
    }
    val pulse by rememberInfiniteTransition(label = "tour").animateFloat(0f, 1f, infiniteRepeatable(tween(1_100), RepeatMode.Reverse), label = "pulse")
    val accent = MaterialTheme.colorScheme.primaryContainer

    BoxWithConstraints(
        Modifier.fillMaxSize().testTag("tour")
            // Being on top is enough to keep touches from the app below. Don't consume them: a finger that moves a
            // little during a tap would then cancel the click on Next.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
    ) {
        val showHole = rect != null
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(Color.Black.copy(alpha = 0.74f))
            if (showHole) {
                val pad = 6.dp.toPx()
                val h = hole.value
                val corner = CornerRadius(26.dp.toPx())
                val at = androidx.compose.ui.geometry.Offset(h.left - pad, h.top - pad)
                val size = androidx.compose.ui.geometry.Size(h.width + 2 * pad, h.height + 2 * pad)
                drawRoundRect(Color.Black, at, size, corner, blendMode = BlendMode.Clear)
                val grow = 5.dp.toPx() * pulse
                drawRoundRect(
                    accent.copy(alpha = 1f - 0.5f * pulse), androidx.compose.ui.geometry.Offset(at.x - grow, at.y - grow),
                    androidx.compose.ui.geometry.Size(size.width + 2 * grow, size.height + 2 * grow), corner, Stroke(3.dp.toPx()),
                )
            }
        }
        // The card goes where there is more room: under the target, or above it.
        val density = LocalDensity.current
        val full = with(density) { maxHeight.toPx() }
        val r = rect
        val below = r != null && full - r.bottom > r.top
        val room = if (r == null) 0f else if (below) full - r.bottom else r.top
        val tight = r != null && with(density) { room.toDp() } < 250.dp
        val place = when {
            r == null -> Modifier.align(Alignment.Center)
            tight -> Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)
            below -> Modifier.align(Alignment.TopCenter).padding(top = with(density) { r.bottom.toDp() } + 20.dp)
            else -> Modifier.align(Alignment.BottomCenter).padding(bottom = with(density) { (full - r.top).toDp() } + 20.dp)
        }
        Box(place.padding(horizontal = 20.dp).then(if (r == null || tight) Modifier.safeDrawingPadding() else Modifier)) {
            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 8.dp, modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(step.title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(step.text), style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.tour_count, at + 1, steps.size), Modifier.weight(1f),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val last = step == steps.last()
                        if (!last) TextButton(onClick = onEnd, modifier = Modifier.testTag("tour_skip")) { Text(stringResource(R.string.tour_skip)) }
                        Button(onClick = { if (last) onEnd() else tour.step = steps[at + 1] }, modifier = Modifier.testTag("tour_next")) {
                            Text(stringResource(if (last) R.string.tour_finish else if (at == 0) R.string.tour_start else R.string.tour_next))
                        }
                    }
                }
            }
        }
    }
}
