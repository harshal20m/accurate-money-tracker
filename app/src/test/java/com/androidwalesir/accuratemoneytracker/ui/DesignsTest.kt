package com.androidwalesir.accuratemoneytracker.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign
import com.androidwalesir.accuratemoneytracker.ui.theme.Designs
import com.androidwalesir.accuratemoneytracker.ui.theme.WallpaperArt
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
