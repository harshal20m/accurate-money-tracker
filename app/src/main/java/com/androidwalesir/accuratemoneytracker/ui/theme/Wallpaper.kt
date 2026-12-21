package com.androidwalesir.accuratemoneytracker.ui.theme

import androidx.core.view.WindowCompat
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The last full-size wallpaper, so coming back to the app shows it at once. One is about 13 MB. */
private object WallpaperCache {
    @Volatile var key: Pair<AppDesign, IntSize>? = null
    @Volatile var image: ImageBitmap? = null
}

/**
 * The design's wallpaper behind the whole app. [calm]: a veil in its plain colour lies over it, for screens with lists
 * and text. The calendar shows it in full, with a veil only behind the title.
 */
@Composable
fun Wallpaper(design: AppDesign, calm: Boolean, modifier: Modifier = Modifier) {
    val c = Designs.colors(design) ?: return
    var size by remember { mutableStateOf(IntSize.Zero) }
    var image by remember(design) { mutableStateOf(WallpaperCache.image?.takeIf { WallpaperCache.key?.first == design }) }
    LaunchedEffect(design, size) {
        if (size.width == 0 || size.height == 0 || WallpaperCache.key == design to size) return@LaunchedEffect
        val drawn = withContext(Dispatchers.Default) { WallpaperArt.render(design, size.width, size.height) }
        WallpaperCache.image = drawn
        WallpaperCache.key = design to size
        image = drawn
    }
    val window = LocalActivity.current?.window
    LaunchedEffect(design, calm, window) {
        if (window != null) WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = !c.dark && (calm || !c.darkBottom)
    }
    val shown by animateFloatAsState(if (image != null) 1f else 0f, tween(350), label = "wallpaper")
    val veil by animateFloatAsState(if (calm) 1f else 0f, tween(300), label = "calm")
    Canvas(modifier.fillMaxSize().background(c.base).onSizeChanged { size = it }) {
        // While the window changes size (a keyboard, a fold) the old picture is stretched for a moment.
        image?.let { drawImage(it, dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()), alpha = shown) }
        if (veil < 1f && c.veil.alpha > 0f) {
            val high = 132.dp.toPx()
            drawRect(Brush.verticalGradient(0f to c.veil, 0.62f to c.veil, 1f to c.veil.copy(alpha = 0f), endY = high), size = this.size.copy(height = high), alpha = 1f - veil)
        }
        if (veil > 0f) drawRect(c.base, alpha = c.calm * veil)
    }
}
