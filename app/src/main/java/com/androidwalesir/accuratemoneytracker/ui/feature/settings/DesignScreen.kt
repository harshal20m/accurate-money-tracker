package com.androidwalesir.accuratemoneytracker.ui.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign
import com.androidwalesir.accuratemoneytracker.ui.theme.DesignColors
import com.androidwalesir.accuratemoneytracker.ui.theme.Designs
import com.androidwalesir.accuratemoneytracker.ui.theme.LightFallback
import com.androidwalesir.accuratemoneytracker.ui.theme.WallpaperArt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@StringRes
fun AppDesign.labelRes() = when (this) {
    AppDesign.NONE -> R.string.design_none
    AppDesign.AURORA -> R.string.design_aurora
    AppDesign.BOTANICAL -> R.string.design_botanical
    AppDesign.CITY_LIGHTS -> R.string.design_city
    AppDesign.MOUNTAIN_DAWN -> R.string.design_dawn
    AppDesign.BLOCK_PRINT -> R.string.design_block
    AppDesign.GREAT_WAVES -> R.string.design_waves
    AppDesign.POP_SHAPES -> R.string.design_pop
    AppDesign.MIDNIGHT_GOLD -> R.string.design_gold
    AppDesign.EMERALD_DECO -> R.string.design_emerald
    AppDesign.ROSE_NOIR -> R.string.design_rose
    AppDesign.CELESTIAL -> R.string.design_celestial
    AppDesign.BLACK_MARBLE -> R.string.design_marble
    AppDesign.AMETHYST -> R.string.design_amethyst
}

@StringRes
private fun AppDesign.hintRes() = when (this) {
    AppDesign.NONE -> R.string.design_none_hint
    AppDesign.AURORA -> R.string.design_aurora_hint
    AppDesign.BOTANICAL -> R.string.design_botanical_hint
    AppDesign.CITY_LIGHTS -> R.string.design_city_hint
    AppDesign.MOUNTAIN_DAWN -> R.string.design_dawn_hint
    AppDesign.BLOCK_PRINT -> R.string.design_block_hint
    AppDesign.GREAT_WAVES -> R.string.design_waves_hint
    AppDesign.POP_SHAPES -> R.string.design_pop_hint
    AppDesign.MIDNIGHT_GOLD -> R.string.design_gold_hint
    AppDesign.EMERALD_DECO -> R.string.design_emerald_hint
    AppDesign.ROSE_NOIR -> R.string.design_rose_hint
    AppDesign.CELESTIAL -> R.string.design_celestial_hint
    AppDesign.BLACK_MARBLE -> R.string.design_marble_hint
    AppDesign.AMETHYST -> R.string.design_amethyst_hint
}

/** Settings → Design: every design as a small calendar; a tap puts it on at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesignScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val p by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.design_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            GridCells.Adaptive(152.dp), Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(stringResource(R.string.design_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(AppDesign.entries, key = { it.name }) { d -> DesignCard(d, p.design == d) { vm.setDesign(d) } }
            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/** A design to tap. [compact] is for the setup, where three stand side by side. */
@Composable
internal fun DesignCard(d: AppDesign, on: Boolean, compact: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        selected = on, onClick = onClick, shape = RoundedCornerShape(if (compact) 20.dp else 26.dp), color = scheme.surfaceContainerLow, contentColor = scheme.onSurface,
        border = if (on) BorderStroke(3.dp, scheme.primary) else BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.semantics { role = Role.RadioButton }.testTag("design_${d.name}"),
    ) {
        Column(Modifier.padding(if (compact) 5.dp else 8.dp)) {
            Preview(d, Modifier.fillMaxWidth().aspectRatio(if (compact) 0.72f else 0.62f).clip(RoundedCornerShape(if (compact) 16.dp else 19.dp)).clearAndSetSemantics { })
            if (compact) Text(
                (if (on) "✓ " else "") + stringResource(d.labelRes()), Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1,
                autoSize = TextAutoSize.StepBased(8.sp, MaterialTheme.typography.labelMedium.fontSize, 0.5.sp),
            ) else Text((if (on) "✓ " else "") + stringResource(d.labelRes()), Modifier.padding(start = 6.dp, end = 6.dp, top = 8.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (!compact) Text(stringResource(d.hintRes()), Modifier.padding(start = 6.dp, end = 6.dp, bottom = 4.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, minLines = 2, maxLines = 2)
        }
    }
}

/** Drawn one after the other, so opening the screen doesn't use every core at once. */
private val drawing = Mutex()

@Composable
private fun Preview(d: AppDesign, modifier: Modifier) {
    val c = Designs.colors(d)
    val art by produceState<ImageBitmap?>(null, d) {
        if (d != AppDesign.NONE) value = drawing.withLock { withContext(Dispatchers.Default) { WallpaperArt.render(d, PREVIEW_W, PREVIEW_H) } }
    }
    Canvas(modifier) {
        if (c == null) plain() else {
            drawRect(c.base)
            // Cut from the top, as the calendar shows it.
            art?.let { drawImage(it, srcSize = IntSize(PREVIEW_W, (PREVIEW_W * size.height / size.width).toInt().coerceAtMost(PREVIEW_H)), dstSize = IntSize(size.width.toInt(), size.height.toInt())) }
            if (c.veil.alpha > 0) drawRect(Brush.verticalGradient(0f to c.veil, 1f to c.veil.copy(alpha = 0f), endY = size.height * 0.2f), size = Size(size.width, size.height * 0.2f))
            screen(c.text, c.card, c.tile, listOf(c.cell, c.heat1, c.heat2, c.heat3), c.accent, c.nav, c.navOn, c.aiButton, c.addButton)
        }
    }
}

private const val PREVIEW_W = 300
private const val PREVIEW_H = 651

private fun DrawScope.plain() {
    val s = LightFallback
    drawRect(s.background)
    screen(s.onSurface, s.surfaceContainerLow, s.surfaceContainerHigh, listOf(s.surfaceContainerLow, s.secondaryContainer, s.secondaryContainer, s.primaryContainer), s.primary, s.surfaceContainerHigh, s.secondaryContainer, s.tertiaryContainer, s.primaryContainer)
}

/** The calendar in miniature: title, totals, days, buttons and the bar. */
private fun DrawScope.screen(text: Color, card: Color, tile: Color, heat: List<Color>, accent: Color, nav: Color, navOn: Color, ai: Color, add: Color) {
    val u = size.width / 100f
    fun box(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color) = drawRoundRect(c, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(r * u))
    box(7f, 9f, 42f, 5f, 2.5f, text); for (i in 0..2) drawCircle(text, 2.4f * u, Offset((70f + i * 10) * u, 11.5f * u))
    box(5f, 20f, 90f, 25f, 7f, card); for (i in 0..2) box(8f + i * 28.6f, 24f, 26.6f, 17f, 5f, tile)
    box(5f, 49f, 22f, 8f, 4f, accent)
    val days = "0000113" + "2200100" + "0210013" + "1200000"
    days.forEachIndexed { i, ch ->
        if (i < 2) return@forEachIndexed
        val x = 5f + i % 7 * 13f; val y = 61f + i / 7 * 16f
        box(x, y, 12f, 14.6f, 3.4f, heat[ch - '0'])
        if (i == 22) drawRoundRect(accent, Offset(x * u, y * u), Size(12 * u, 14.6f * u), CornerRadius(3.4f * u), Stroke(1f * u))
    }
    val bottom = size.height / u
    box(70f, bottom - 38f, 25f, 8f, 4f, ai); box(72f, bottom - 28f, 23f, 10f, 4.6f, add)
    box(5f, bottom - 16f, 90f, 12f, 6f, nav); box(6.5f, bottom - 14.5f, 21f, 9f, 4.5f, navOn)
}
