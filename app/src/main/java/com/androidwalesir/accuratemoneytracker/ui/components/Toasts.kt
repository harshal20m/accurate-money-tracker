package com.androidwalesir.accuratemoneytracker.ui.components

import com.androidwalesir.accuratemoneytracker.ui.theme.solidSurface
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import com.androidwalesir.accuratemoneytracker.ui.theme.incomeColor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Picks the animated icon: a drawn tick with a burst, a bin that swallows the entry, or a wobbling "!". */
enum class ToastKind { SAVED, DELETED, WARNING }

data class AppToast(
    val id: Long,
    val kind: ToastKind,
    @param:StringRes val message: Int,
    val money: Money? = null,
    val type: TransactionType? = null,
    val category: CategoryEntity? = null,
    /** Extra words after the amount, e.g. a merchant or a name. */
    val detail: String? = null,
    val onUndo: (suspend () -> Unit)? = null,
    /** What could come next, as a button of its own. */
    val next: Pair<Int, () -> Unit>? = null,
    val shownAt: Long = SystemClock.elapsedRealtime(),
) {
    /** Part of [total] still left: one countdown, even when the toast moves from a closing sheet to the app. */
    fun left(total: Long): Float = (1f - (SystemClock.elapsedRealtime() - shownAt).toFloat() / total).coerceIn(0f, 1f)
}

/**
 * Feedback after every save and delete. View models call [show]; the one visible [ToastHost] draws it.
 * It outlives the screen that asked for it, so Undo still works after the edit screen has closed.
 */
@Singleton
class ToastCenter @Inject constructor() {
    private val scope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    private val _current = MutableStateFlow<AppToast?>(null)
    val current = _current.asStateFlow()
    private var nextId = 0L

    /** Open bottom sheets with their own host: the app-wide one stays quiet behind them. */
    internal val sheetHosts = MutableStateFlow(0)

    fun show(
        kind: ToastKind, @StringRes message: Int, money: Money? = null, type: TransactionType? = null,
        category: CategoryEntity? = null, detail: String? = null, onUndo: (suspend () -> Unit)? = null, next: Pair<Int, () -> Unit>? = null,
    ) {
        _current.value = AppToast(++nextId, kind, message, money, type, category, detail?.takeIf { it.isNotBlank() }, onUndo, next)
    }

    fun saved(@StringRes message: Int, detail: String? = null) = show(ToastKind.SAVED, message, detail = detail)
    fun deleted(@StringRes message: Int, detail: String? = null) = show(ToastKind.DELETED, message, detail = detail)

    fun undo(t: AppToast) {
        val action = t.onUndo ?: return
        // Only the first tap counts.
        if (!_current.compareAndSet(t, null)) return
        scope.launch {
            action()
            saved(R.string.toast_undone)
        }
    }

    fun dismiss(id: Long) = _current.update { if (it?.id == id) null else it }
}

@HiltViewModel
class ToastViewModel @Inject constructor(val center: ToastCenter) : ViewModel()

val LocalToasts = staticCompositionLocalOf { ToastCenter() }

/** Off = toasts appear and disappear without moving (Settings → Animations). */
val LocalToastAnimations = staticCompositionLocalOf { true }

private const val SHOW_MS = 4_000L
private const val SHOW_WITH_UNDO_MS = 6_000L

/** [inSheet]: this host sits in a bottom sheet (a window above the app) and takes over while it is open. */
@Composable
fun ToastHost(modifier: Modifier = Modifier, inSheet: Boolean = false) {
    val center = LocalToasts.current
    val animate = LocalToastAnimations.current
    val current by center.current.collectAsStateWithLifecycle()
    val sheets by center.sheetHosts.collectAsStateWithLifecycle()
    val toast = current.takeIf { inSheet || sheets == 0 }
    if (inSheet) DisposableEffect(center) {
        center.sheetHosts.update { it + 1 }
        onDispose { center.sheetHosts.update { it - 1 } }
    }
    val a11y = LocalAccessibilityManager.current
    val haptics = LocalHapticFeedback.current
    fun showFor(t: AppToast): Long {
        val ms = if (t.onUndo != null) SHOW_WITH_UNDO_MS else SHOW_MS
        // Longer for people who asked the system for more time to act.
        return a11y?.calculateRecommendedTimeoutMillis(ms, containsIcons = true, containsText = true, containsControls = t.onUndo != null) ?: ms
    }

    LaunchedEffect(toast?.id) {
        val t = toast ?: return@LaunchedEffect
        haptics.performHapticFeedback(if (t.kind == ToastKind.WARNING) HapticFeedbackType.Reject else HapticFeedbackType.Confirm)
        val total = showFor(t)
        delay((t.left(total) * total).toLong())
        center.dismiss(t.id)
    }

    AnimatedContent(
        targetState = toast,
        modifier = modifier,
        contentKey = { it?.id },
        contentAlignment = Alignment.TopCenter,
        transitionSpec = {
            if (!animate) EnterTransition.None togetherWith ExitTransition.None
            else (slideInVertically(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) { -it * 3 / 2 } +
                scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), initialScale = 0.6f) + fadeIn(tween(120))) togetherWith
                (slideOutVertically(tween(220)) { -it * 3 / 2 } + scaleOut(tween(220), targetScale = 0.8f) + fadeOut(tween(180)))
        },
        label = "toast",
    ) { t ->
        if (t == null) Box(Modifier) else ToastCard(t, animate, showFor(t), onUndo = { center.undo(t) }, onDismiss = { center.dismiss(t.id) })
    }
}

@Composable
private fun ToastCard(t: AppToast, animate: Boolean, showMs: Long, onUndo: () -> Unit, onDismiss: () -> Unit) {
    val (container, accent) = when (t.kind) {
        ToastKind.SAVED -> MaterialTheme.colorScheme.surfaceContainerHighest to incomeColor()
        ToastKind.DELETED -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.error
        ToastKind.WARNING -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
    }
    val left = remember(t.id) { Animatable(t.left(showMs)) }
    LaunchedEffect(t.id) { if (animate && t.onUndo != null) left.animateTo(0f, tween((left.value * showMs).toInt(), easing = LinearEasing)) }

    Surface(
        shape = RoundedCornerShape(28.dp), color = container, shadowElevation = 8.dp,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 480.dp).testTag("toast")
            // Flick it up and away.
            .pointerInput(t.id) { detectVerticalDragGestures { _, dy -> if (dy < -12f) onDismiss() } },
    ) {
        Column {
            Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                ToastIcon(t, animate, accent)
                Column(Modifier.weight(1f, fill = t.onUndo != null).padding(horizontal = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                    Text(stringResource(t.message), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    val sign = when (t.type) { TransactionType.INCOME -> "+"; TransactionType.EXPENSE -> "−"; else -> "" }
                    val line = listOfNotNull(
                        t.money?.let { sign + LocalFormatting.current.money.format(it) },
                        t.category?.let { "${it.icon} ${categoryName(it)}".trim() },
                        t.detail,
                    ).joinToString(" · ")
                    if (line.isNotEmpty()) Text(
                        line, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (t.onUndo != null) FilledTonalButton(onClick = onUndo, modifier = Modifier.testTag("toast_undo")) { Text(stringResource(R.string.action_undo)) }
            }
            t.next?.let { (label, go) -> androidx.compose.material3.TextButton({ onDismiss(); go() }, Modifier.align(Alignment.End).padding(end = 12.dp).testTag("toast_next")) { Text(stringResource(label)) } }
            // How long Undo stays available.
            if (animate && t.onUndo != null) Box(
                Modifier.fillMaxWidth().height(3.dp).graphicsLayer { scaleX = left.value }.background(accent),
            )
        }
    }
}

@Composable
private fun ToastIcon(t: AppToast, animate: Boolean, accent: Color) {
    val p = remember(t.id) { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(t.id) { p.animateTo(1f, tween(if (t.kind == ToastKind.DELETED) 1_000 else 750, delayMillis = 120, easing = FastOutSlowInEasing)) }
    val on = solidSurface()
    Canvas(Modifier.size(44.dp)) {
        when (t.kind) {
            ToastKind.SAVED -> tick(p.value, accent, on)
            ToastKind.DELETED -> bin(p.value, accent, on)
            ToastKind.WARNING -> warning(p.value, accent, on)
        }
    }
}

/** Progress of one stretch [from]..[to] of the whole animation, 0..1. */
private fun part(p: Float, from: Float, to: Float) = ((p - from) / (to - from)).coerceIn(0f, 1f)

private fun DrawScope.tick(p: Float, color: Color, on: Color) {
    val c = center
    val r = size.minDimension * 0.33f
    val stroke = size.minDimension * 0.075f
    // A burst of dots leaves the circle as the tick lands.
    val burst = part(p, 0.45f, 1f)
    if (burst > 0f && burst < 1f) repeat(10) { i ->
        val a = 2 * PI.toFloat() * i / 10
        val d = r + (size.minDimension / 2 - r) * burst
        drawCircle(color.copy(alpha = 1 - burst), stroke * 0.55f, c + Offset(cos(a), sin(a)) * d)
    }
    drawCircle(color, r * part(p, 0f, 0.35f), c)
    val a = c + Offset(-r * 0.45f, r * 0.02f)
    val b = c + Offset(-r * 0.1f, r * 0.36f)
    val e = c + Offset(r * 0.48f, -r * 0.32f)
    val first = part(p, 0.3f, 0.45f)
    val second = part(p, 0.45f, 0.7f)
    if (first > 0f) drawLine(on, a, a + (b - a) * first, stroke, StrokeCap.Round)
    if (second > 0f) drawLine(on, b, b + (e - b) * second, stroke, StrokeCap.Round)
}

private fun DrawScope.bin(p: Float, color: Color, on: Color) {
    val w = size.width
    val h = size.height
    val open = part(p, 0f, 0.2f) - part(p, 0.55f, 0.7f)
    val shake = part(p, 0.7f, 1f).let { if (it < 1f) sin(it * 4 * PI.toFloat()) * (1 - it) * 10f else 0f }
    rotate(shake, Offset(w / 2, h * 0.85f)) {
        // The slip of paper drops in while the lid is up.
        val fall = part(p, 0.12f, 0.55f)
        if (fall > 0f && fall < 1f) drawRoundRect(
            color.copy(alpha = 0.55f), Offset(w * 0.42f, h * (0.02f + 0.42f * fall)), Size(w * 0.16f, h * 0.2f), CornerRadius(w * 0.03f),
        )
        drawRoundRect(color, Offset(w * 0.28f, h * 0.36f), Size(w * 0.44f, h * 0.48f), CornerRadius(w * 0.08f))
        listOf(0.4f, 0.5f, 0.6f).forEach { x ->
            drawLine(on.copy(alpha = 0.8f), Offset(w * x, h * 0.46f), Offset(w * x, h * 0.74f), w * 0.035f, StrokeCap.Round)
        }
        rotate(-38f * open, Offset(w * 0.24f, h * 0.3f)) {
            drawRoundRect(color, Offset(w * 0.22f, h * 0.25f), Size(w * 0.56f, h * 0.08f), CornerRadius(w * 0.04f))
            drawRoundRect(color, Offset(w * 0.42f, h * 0.18f), Size(w * 0.16f, h * 0.08f), CornerRadius(w * 0.03f))
        }
    }
}

private fun DrawScope.warning(p: Float, color: Color, on: Color) {
    val r = size.minDimension * 0.34f
    rotate(sin(p * 4 * PI.toFloat()) * (1 - p) * 22f) {
        drawCircle(color, r * part(p, 0f, 0.3f), center)
        if (p > 0.2f) {
            drawLine(on, center + Offset(0f, -r * 0.5f), center + Offset(0f, r * 0.12f), r * 0.2f, StrokeCap.Round)
            drawCircle(on, r * 0.12f, center + Offset(0f, r * 0.48f))
        }
    }
}
