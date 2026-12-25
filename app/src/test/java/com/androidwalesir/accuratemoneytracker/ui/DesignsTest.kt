package com.androidwalesir.accuratemoneytracker.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign
import com.androidwalesir.accuratemoneytracker.ui.theme.Designs
import com.androidwalesir.accuratemoneytracker.ui.theme.WallpaperArt
import com.androidwalesir.accuratemoneytracker.ui.theme.withMatchingContainers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DesignsTest {
    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    /** 4.5 is the usual minimum for text, 3 for large or bold text and buttons. */
    @Test fun everyTextIsReadable() {
        val bad = mutableListOf<String>()
        for (d in AppDesign.entries) {
            val c = Designs.colors(d) ?: continue
            val s = c.scheme()
            fun check(what: String, text: Color, on: Color, min: Float) {
                val ground = on.compositeOver(c.base)
                contrast(text.compositeOver(ground), ground).let { if (it < min) bad += "$d: $what ${"%.2f".format(it)} < $min" }
            }
            for ((where, on) in listOf("page" to c.base, "card" to c.card, "bar" to c.nav, "sheet" to c.solidCard, "dialog" to s.surfaceContainerHigh, "chip" to s.secondaryContainer, "badge" to s.primaryContainer, "warm" to s.tertiaryContainer, "alarm" to s.errorContainer))
                check("text on $where", c.text, on, 4.5f)
            for ((where, on) in listOf("page" to c.base, "card" to c.card, "bar" to c.nav, "dialog" to s.surfaceContainerHigh)) check("small text on $where", c.muted, on, 4.5f)
            check("days", c.text, c.cell, 4.5f); check("days with little", c.text, c.heat1, 4.5f); check("days with more", c.text, c.heat2, 3f); check("days with most", c.onHeat3, c.heat3, 3f)
            check("accent as text", c.accent, c.base, 4.5f); check("on accent", c.onAccent, c.accent, 4.5f)
            check("add button", c.onAddButton, c.addButton, 3f); check("AI button", c.onAiButton, c.aiButton, 3f)
            check("spent", c.red, c.card, 4.5f); check("income", c.green, c.card, 4.5f); check("on error", s.onError, s.error, 4.5f); check("tertiary", s.tertiary, c.base, 4.5f)
        }
        assertEquals(bad.joinToString("\n"), 0, bad.size)
    }

    /** The phone's own colours: Android 17's dark ones (a light lilac among them) and the grey style of both themes. */
    @Test fun tilesAreReadableInThePhonesColours() {
        fun c(rgb: Long) = Color(0xFF000000 or rgb)
        val lilac = mapOf(3100 to 0xEFDBFFL, 3700 to 0x513F66L, 3900 to 0x241338L)
        val grey = (1..3).flatMap { p -> listOf(p * 1000 + 100 to 0xE2E2E2L, p * 1000 + 700 to 0x474747L, p * 1000 + 900 to 0x1B1B1BL) }.toMap()
        val dark17 = darkColorScheme(
            surface = c(0x0D0E12), onSurfaceVariant = c(0xA9AAB5), primaryContainer = c(0x445274), onPrimaryContainer = c(0xDAE3FF),
            secondaryContainer = c(0x353B4D), onSecondaryContainer = c(0xB8BFD5), tertiaryContainer = c(0xE1C8F8), onTertiaryContainer = c(0x523F67),
        )
        val greyDark = darkColorScheme(
            surface = c(0x131313), onSurfaceVariant = c(0xC6C6C6), primaryContainer = c(0xD4D4D4), onPrimaryContainer = c(0x000000),
            secondaryContainer = c(0x474747), onSecondaryContainer = c(0xE2E2E2), tertiaryContainer = c(0x919191), onTertiaryContainer = c(0x000000),
        )
        val greyLight = lightColorScheme(
            surface = c(0xF9F9F9), onSurfaceVariant = c(0x474747), primaryContainer = c(0x3B3B3B), onPrimaryContainer = c(0xFFFFFF),
            secondaryContainer = c(0xD4D4D4), onSecondaryContainer = c(0x1B1B1B), tertiaryContainer = c(0x747474), onTertiaryContainer = c(0xFFFFFF),
        )
        for ((name, dark, scheme, tones) in listOf(Look("17 dark", true, dark17, lilac), Look("grey dark", true, greyDark, grey), Look("grey light", false, greyLight, grey))) {
            val s = scheme.withMatchingContainers(dark) { palette, shade -> c(tones.getValue(palette * 1000 + shade)) }
            for ((container, text) in listOf(s.primaryContainer to s.onPrimaryContainer, s.secondaryContainer to s.onSecondaryContainer, s.tertiaryContainer to s.onTertiaryContainer)) {
                // FeatureTile and HeroCard, and the plain container.
                for (alpha in listOf(0.55f, 0.6f, 1f)) {
                    val ground = container.copy(alpha = alpha).compositeOver(s.surface)
                    assertTrue("$name: title at $alpha ${contrast(text, ground)}", contrast(text, ground) >= 4.5f)
                    if (alpha == 0.55f) assertTrue("$name: small text ${contrast(s.onSurfaceVariant, ground)}", contrast(s.onSurfaceVariant, ground) >= 4.5f)
                }
            }
        }
        // Colours that fit are left alone.
        val s = dark17.withMatchingContainers(true) { p, shade -> c(lilac.getValue(p * 1000 + shade)) }
        assertEquals(dark17.primaryContainer, s.primaryContainer)
        assertEquals(dark17.secondaryContainer, s.secondaryContainer)
    }

    private data class Look(val name: String, val dark: Boolean, val scheme: ColorScheme, val tones: Map<Int, Long>)

    @Test fun wallpapersAreDrawnAndAlwaysTheSame() {
        for (d in AppDesign.entries - AppDesign.NONE) {
            val a = WallpaperArt.render(d, 100, 217).asAndroidBitmap()
            assertTrue("$d is a picture", (0 until 100 step 7).flatMap { x -> (0 until 217 step 9).map { y -> a.getPixel(x, y) } }.toSet().size > 4)
            assertTrue("$d fills everything", (0 until 100).all { x -> (0 until 217 step 4).all { y -> a.getPixel(x, y) ushr 24 == 255 } })
            assertTrue("$d is the same every time", a.sameAs(WallpaperArt.render(d, 100, 217).asAndroidBitmap()))
            // A tablet on its side.
            WallpaperArt.render(d, 320, 200)
        }
        assertNull(Designs.colors(AppDesign.NONE))
        assertEquals(AppDesign.entries.size - 1, AppDesign.entries.count { Designs.colors(it) != null })
    }
}
