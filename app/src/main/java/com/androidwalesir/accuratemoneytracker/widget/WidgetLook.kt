package com.androidwalesir.accuratemoneytracker.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.glance.color.ColorProvider
import androidx.glance.color.ColorProviders
import androidx.glance.unit.ColorProvider
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign
import com.androidwalesir.accuratemoneytracker.data.prefs.ThemeMode
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefs
import com.androidwalesir.accuratemoneytracker.ui.theme.Designs
import com.androidwalesir.accuratemoneytracker.ui.theme.WallpaperArt
import com.androidwalesir.accuratemoneytracker.ui.theme.heatColors
import com.androidwalesir.accuratemoneytracker.ui.theme.plainScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The app's look (its design, or its theme and colours) for the widgets. */
class WidgetLook private constructor(private val design: AppDesign, light: ColorScheme, dark: ColorScheme) {
    private val own = Designs.colors(design)
    val colors: ColorProviders = androidx.glance.material3.ColorProviders(light, dark)
    val background: ColorProvider = own?.let { ColorProvider(it.base, it.base) } ?: ColorProvider(light.surface, dark.surface)

    class Day(val background: ColorProvider, val text: ColorProvider, val solid: ColorProvider)

    /** A day's colours for each heat level, the same as in the app's calendar. */
    val days: List<Day> = heatColors(light, own).zip(heatColors(dark, own)) { l, d ->
        fun solid(c: Color) = own?.let { c.compositeOver(it.base) } ?: c
        Day(ColorProvider(l.first, d.first), ColorProvider(l.second, d.second), ColorProvider(solid(l.first), solid(d.first)))
    }

    /** The picture if it was drawn before. */
    fun drawn(context: Context, widthDp: Float, heightDp: Float): Bitmap? {
        val (w, h, _) = pixels(context, widthDp, heightDp)
        return pictures[Triple(design, w, h)]
    }

    /** Sharp enough, and small enough to hand to the launcher (one picture for each way the phone is held). */
    private fun pixels(context: Context, widthDp: Float, heightDp: Float): Triple<Int, Int, Float> {
        val scale = minOf(context.resources.displayMetrics.density, 800f / maxOf(widthDp, heightDp, 1f))
        return Triple((widthDp * scale).toInt().coerceAtLeast(1), (heightDp * scale).toInt().coerceAtLeast(1), scale)
    }

    /** The design's wallpaper with round corners, or null without a design. Slow: not for the main thread. */
    fun picture(context: Context, widthDp: Float, heightDp: Float): Bitmap? {
        val c = own ?: return null
        val (w, h, scale) = pixels(context, widthDp, heightDp)
        return synchronized(drawing) {
            pictures[Triple(design, w, h)] ?: run {
                val art = WallpaperArt.render(design, w, h, PART[design] ?: 0f).asAndroidBitmap()
                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
                Canvas(out).apply {
                    drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), RADIUS * scale, RADIUS * scale, paint)
                    // The same veil as on the app's screens with text.
                    drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), RADIUS * scale, RADIUS * scale, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.base.copy(alpha = c.calm).toArgb() })
                }
                out.also { pictures.put(Triple(design, w, h), it) }
            }
        }
    }

    /** Draws what [drawn] will be asked for. */
    suspend fun prepare(context: Context, sizes: List<DpSize>) = withContext(Dispatchers.Default) {
        for (s in sizes) if (s != DpSize.Zero) picture(context, s.width.value, s.height.value)
    }

    companion object {
        const val RADIUS = 24f
        private val pictures = object : LruCache<Triple<AppDesign, Int, Int>, Bitmap>(16 shl 20) {
            override fun sizeOf(key: Triple<AppDesign, Int, Int>, value: Bitmap) = value.byteCount
        }
        private val drawing = Any()
        /** A widget is lower than the phone: where the most beautiful part of each scene is. */
        private val PART = mapOf(AppDesign.CITY_LIGHTS to 0.75f, AppDesign.MOUNTAIN_DAWN to 0.6f, AppDesign.GREAT_WAVES to 0.15f, AppDesign.ROSE_NOIR to 0.12f, AppDesign.CELESTIAL to 0.48f, AppDesign.BLACK_MARBLE to 0.3f, AppDesign.AMETHYST to 0.84f)

        fun of(context: Context, p: UserPrefs): WidgetLook {
            Designs.colors(p.design)?.scheme()?.let { return WidgetLook(p.design, it, it) }
            fun scheme(dark: Boolean) = plainScheme(context, dark, p.dynamicColor, p.theme == ThemeMode.AMOLED)
            return WidgetLook(AppDesign.NONE, scheme(p.theme == ThemeMode.DARK || p.theme == ThemeMode.AMOLED), scheme(p.theme != ThemeMode.LIGHT))
        }
    }
}
