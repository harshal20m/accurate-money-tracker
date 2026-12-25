package com.androidwalesir.accuratemoneytracker.ui.theme

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The wallpapers of the designs, drawn by code: sharp on every screen and no pictures in the app. They are measured in
 * units of a 400 x 868 phone; wider windows get more of the scene instead of a stretched one. Each uses a fixed random
 * seed, so a design looks the same on every phone and every start. Slow enough to need a background thread.
 */
object WallpaperArt {
    /** [from]: which part of the scene a picture too low for all of it shows, 0 = its top, 1 = its bottom. */
    fun render(design: AppDesign, width: Int, height: Int, from: Float = 0f): ImageBitmap {
        val out = ImageBitmap(width, height)
        val scale = max(width / 400f, height / 868f)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(out), Size(width.toFloat(), height.toFloat())) {
            withTransform({ translate(0f, -from * max(0f, 868f * scale - height)); scale(scale, scale, Offset.Zero) }) {
                val art = Art(this, max(400.0, (width / scale).toDouble()), max(868.0, (height / scale).toDouble()))
                when (design) {
                    AppDesign.NONE -> Unit
                    AppDesign.AURORA -> art.aurora()
                    AppDesign.BOTANICAL -> art.botanical()
                    AppDesign.CITY_LIGHTS -> art.city()
                    AppDesign.MOUNTAIN_DAWN -> art.dawn()
                    AppDesign.BLOCK_PRINT -> art.blockPrint()
                    AppDesign.GREAT_WAVES -> art.waves()
                    AppDesign.POP_SHAPES -> art.pop()
                    AppDesign.MIDNIGHT_GOLD -> art.gold()
                    AppDesign.EMERALD_DECO -> art.emerald()
                    AppDesign.ROSE_NOIR -> art.rose()
                    AppDesign.CELESTIAL -> art.celestial()
                    AppDesign.BLACK_MARBLE -> art.marble()
                    AppDesign.AMETHYST -> art.amethyst()
                }
            }
        }
        return out
    }
}

/** A small fixed-seed generator (mulberry32), the same one the drafts of the designs used. */
private class Dice(private var a: Int) {
    operator fun invoke(): Double {
        a += 0x6D2B79F5
        var t = (a xor (a ushr 15)) * (1 or a)
        t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
        return (t xor (t ushr 14)).toUInt().toDouble() / 4294967296.0
    }
}

private fun rgb(hex: Long) = Color(0xFF000000 or hex)

/** One decimal, as a path string needs it. */
private fun n(v: Double): String = ((v * 10).roundToInt() / 10.0).toString()

private class Art(private val s: DrawScope, private val w: Double, private val h: Double) {

    // ---- brushes and shapes ----

    private fun rect(c: Color, x: Double = 0.0, y: Double = 0.0, rw: Double = w, rh: Double = h, alpha: Float = 1f) =
        s.drawRect(c, Offset(x.toFloat(), y.toFloat()), Size(rw.toFloat(), rh.toFloat()), alpha)

    /** Top to bottom over the given stretch, or over everything. */
    private fun shade(vararg stops: Pair<Float, Color>, y: Double = 0.0, rh: Double = h) =
        s.drawRect(Brush.verticalGradient(*stops, startY = y.toFloat(), endY = (y + rh).toFloat()), Offset(0f, y.toFloat()), Size(w.toFloat(), rh.toFloat()))

    private fun dot(x: Double, y: Double, r: Double, c: Color, alpha: Float = 1f) = s.drawCircle(c, r.toFloat(), Offset(x.toFloat(), y.toFloat()), alpha)
    private fun ring(x: Double, y: Double, r: Double, c: Color, stroke: Double, alpha: Float = 1f) =
        s.drawCircle(c, r.toFloat(), Offset(x.toFloat(), y.toFloat()), alpha, Stroke(stroke.toFloat()))
    private fun glow(x: Double, y: Double, r: Double, from: Color, to: Color) =
        s.drawCircle(Brush.radialGradient(listOf(from, to), Offset(x.toFloat(), y.toFloat()), r.toFloat()), r.toFloat(), Offset(x.toFloat(), y.toFloat()))

    private fun path(d: String): Path = PathParser().parsePathString(d).toPath()
    private fun fill(d: String, c: Color, alpha: Float = 1f) = s.drawPath(path(d), SolidColor(c), alpha)
    private fun line(d: String, c: Color, width: Double, alpha: Float = 1f, cap: StrokeCap = StrokeCap.Butt) = s.drawPath(path(d), SolidColor(c), alpha, Stroke(width.toFloat(), cap = cap))

    /** Moves, then turns, then sizes what [draw] paints around (0, 0). */
    private inline fun at(x: Double, y: Double, turn: Double = 0.0, size: Double = 1.0, crossinline draw: () -> Unit) = s.withTransform({
        translate(x.toFloat(), y.toFloat())
        rotate(turn.toFloat(), Offset.Zero)
        scale(size.toFloat(), size.toFloat(), Offset.Zero)
    }) { draw() }

    /** A soft-edged shape in one colour. Drawn small, blurred in software and enlarged: Android 10 and 11 have no blur. */
    private fun soft(d: String, c: Color, sigma: Double, alpha: Float) {
        val k = max(1.0, sigma / 3)
        val pad = sigma * 3
        val sw = ceil((w + pad * 2) / k).toInt()
        val sh = ceil((h + pad * 2) / k).toInt()
        val small = ImageBitmap(sw, sh)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(small), Size(sw.toFloat(), sh.toFloat())) {
            withTransform({ scale((1 / k).toFloat(), (1 / k).toFloat(), Offset.Zero); translate(pad.toFloat(), pad.toFloat()) }) { drawPath(path(d), Color.White) }
        }
        val px = IntArray(sw * sh)
        small.asAndroidBitmap().getPixels(px, 0, sw, 0, 0, sw, sh)
        var a = FloatArray(px.size) { (px[it] ushr 24).toFloat() }
        // Three box blurs come close to a Gaussian one.
        val r = max(1, (sigma / k * 0.94).roundToInt())
        repeat(3) { a = box(a, sw, sh, r, 1, sw); a = box(a, sw, sh, r, sw, 1) }
        val color = (c.red * 255).roundToInt() shl 16 or ((c.green * 255).roundToInt() shl 8) or (c.blue * 255).roundToInt()
        for (i in px.indices) px[i] = (a[i].roundToInt().coerceIn(0, 255) shl 24) or color
        val done = Bitmap.createBitmap(px, sw, sh, Bitmap.Config.ARGB_8888).asImageBitmap()
        s.withTransform({ translate((-pad).toFloat(), (-pad).toFloat()); scale(k.toFloat(), k.toFloat(), Offset.Zero) }) {
            drawImage(done, IntOffset.Zero, IntSize(sw, sh), IntOffset.Zero, IntSize(sw, sh), alpha)
        }
    }

    /** One pass along rows ([step] 1) or columns ([step] = width); [other] leads to the next row or column. */
    private fun box(src: FloatArray, sw: Int, sh: Int, r: Int, step: Int, other: Int): FloatArray {
        val out = FloatArray(src.size)
        val len = if (step == 1) sw else sh
        for (l in 0 until (if (step == 1) sh else sw)) {
            val o = l * other
            var sum = 0f
            for (i in 0..min(r, len - 1)) sum += src[o + i * step]
            for (i in 0 until len) {
                out[o + i * step] = sum / (2 * r + 1)
                if (i + r + 1 < len) sum += src[o + (i + r + 1) * step]
                if (i - r >= 0) sum -= src[o + (i - r) * step]
            }
        }
        return out
    }

    private fun hillLine(x: Double, y: Double, a1: Double, a2: Double, p: Double) = y + sin(x / 88 + p) * a1 + sin(x / 37 + p * 2.3) * a2

    private fun hill(y: Double, a1: Double, a2: Double, p: Double, c: Color, alpha: Float = 1f) {
        val d = StringBuilder("M0 ${n(h)}")
        var x = 0.0
        while (x <= w + 5) { d.append("L${n(x)} ${n(hillLine(x, y, a1, a2, p))}"); x += 5 }
        fill("${d}L${n(w + 5)} ${n(h)}Z", c, alpha)
    }

    /** Taller windows keep what stands on the ground at the bottom. */
    private val drop = h - 868

    // ---- the designs ----

    fun aurora() {
        val r = Dice(7)
        shade(0f to rgb(0x071426), 0.55f to rgb(0x0C2C3F), 1f to rgb(0x0A1B28))
        repeat((120 * w / 400).toInt()) { dot(r() * w, r() * 600, 0.4 + r() * 1.1, Color.White, (0.3 + r() * 0.7).toFloat()) }
        fun band(y: Double, high: Double, c: Long, alpha: Float, p: Double, sigma: Double) {
            val top = StringBuilder()
            var bottom = ""
            var x = -20.0
            while (x <= w + 20) {
                val m = y + sin(x / 70 + p) * 46 + sin(x / 29 + p) * 12
                top.append(if (top.isEmpty()) "M" else "L").append("${n(x)} ${n(m)}")
                bottom = "L${n(x)} ${n(m + high + sin(x / 40 + p) * 22)}$bottom"
                x += 10
            }
            soft("$top${bottom}Z", rgb(c), sigma, alpha)
        }
        band(90.0, 190.0, 0x39E6A4, 0.5f, 0.4, 26.0); band(180.0, 170.0, 0x22B8C9, 0.42f, 1.7, 26.0); band(60.0, 120.0, 0x8F6BFF, 0.5f, 2.9, 26.0)
        band(150.0, 22.0, 0xA8FFDD, 0.55f, 0.6, 9.0); band(250.0, 16.0, 0xB79BFF, 0.4f, 2.2, 9.0)
        hill(720 + drop, 26.0, 9.0, 1.0, rgb(0x0B2433)); hill(770 + drop, 18.0, 7.0, 3.0, rgb(0x071A26))
        repeat((34 * w / 400).toInt()) { i ->
            val x = i * 12.5 + r() * 8 - 6; val high = 46 + r() * 64; val y = h - 28 + r() * 20
            for (k in 0..3) {
                val half = (k + 1.3) * high * 0.085; val t = y - high + k * high * 0.21
                fill("M${n(x)} ${n(t)}L${n(x + half)} ${n(t + high * 0.36)}L${n(x - half)} ${n(t + high * 0.36)}Z", rgb(0x04111A))
            }
        }
    }

    /** A twig with pairs of leaves; [round] leaves are wide, the others narrow. */
    private fun twig(x: Double, y: Double, turn: Double, count: Int, len: Double, c1: Long, c2: Long, round: Boolean) = at(x, y, turn) {
        val long = count * len
        line("M0 0Q${n(long * 0.12)} ${n(-long / 2)} 0 ${n(-long)}", rgb(c2), 2.2)
        for (i in 1..count) {
            val t = i.toDouble() / count
            val k = (1.15 - t * 0.55) * len * 1.35
            for (side in intArrayOf(-1, 1)) at(long * 0.12 * 4 * t * (1 - t) * 0.5, -long * t + 6, side * (48 - t * 14)) {
                val leaf = if (round) "M0 0C${n(k * 0.42)} ${n(-k * 0.25)} ${n(k * 0.34)} ${n(-k * 0.8)} 0 ${n(-k)}C${n(-k * 0.34)} ${n(-k * 0.8)} ${n(-k * 0.42)} ${n(-k * 0.25)} 0 0Z"
                else "M0 0C${n(k * 0.24)} ${n(-k * 0.4)} ${n(k * 0.18)} ${n(-k * 0.8)} 0 ${n(-k * 1.1)}C${n(-k * 0.18)} ${n(-k * 0.8)} ${n(-k * 0.24)} ${n(-k * 0.4)} 0 0Z"
                fill(leaf, rgb(if (i % 3 != 0) c1 else c2))
                line("M0 0L0 ${n(-k * 0.8)}", Color.White, 1.0, 0.35f)
            }
        }
    }

    fun botanical() {
        val r = Dice(3)
        val e = w - 400 // the right-hand side of a wider window
        rect(rgb(0xFAF3E4))
        dot(330 + e, 120.0, 150.0, rgb(0xF3D9B8), 0.65f); dot(40.0, 560.0, 170.0, rgb(0xDDE6CF), 0.8f); dot(360 + e, 800 + drop, 150.0, rgb(0xF1C9B4), 0.6f)
        twig(388 + e, 250.0, -28.0, 7, 30.0, 0x7E9B76, 0x5F7D5B, true); twig(420 + e, 130.0, -62.0, 6, 28.0, 0xD98F62, 0xBE7448, false)
        twig(-14.0, 640.0, 30.0, 8, 31.0, 0x5F7D5B, 0x46624A, true); twig(-6.0, 420.0, 58.0, 6, 25.0, 0xE0B04E, 0xC49335, false)
        twig(300 + e, 900 + drop, -8.0, 7, 33.0, 0x7E9B76, 0x5F7D5B, false); twig(396 + e, 860 + drop, -34.0, 6, 32.0, 0xC9714E, 0xA95737, true)
        twig(70.0, 890 + drop, 14.0, 6, 30.0, 0x94AE88, 0x6D8A66, true); twig(6.0, 30.0, 128.0, 5, 25.0, 0x94AE88, 0x6D8A66, true)
        val seeds = longArrayOf(0xC9714E, 0xE0B04E, 0x5F7D5B)
        repeat((26 * w / 400).toInt()) { i -> dot(r() * w, r() * h, 1.5 + r() * 2.6, rgb(seeds[i % 3]), 0.55f) }
    }

    fun city() {
        val r = Dice(11)
        shade(0f to rgb(0x231B4D), 0.38f to rgb(0x5A3478), 0.66f to rgb(0xC65B7C), 0.86f to rgb(0xF6A36B), 1f to rgb(0xFBC98A))
        repeat((70 * w / 400).toInt()) { dot(r() * w, r() * 330, 0.5 + r(), Color.White, (0.25 + r() * 0.6).toFloat()) }
        val moon = w - 108
        glow(moon, 168.0, 135.0, rgb(0xFFE9C9).copy(alpha = 0.75f), rgb(0xFFE9C9).copy(alpha = 0f))
        dot(moon, 168.0, 46.0, rgb(0xFFF0D6)); dot(moon - 14, 158.0, 9.0, rgb(0xF1D9B4)); dot(moon + 14, 182.0, 6.0, rgb(0xF1D9B4))
        fun row(base: Double, low: Double, high: Double, c: Color, lit: Color?) {
            var x = -8.0
            while (x < w) {
                val bw = 26 + r() * 36; val bh = low + r() * (high - low); val y = base + drop - bh
                rect(c, x, y, bw + 1, h - y)
                val roof = r()
                if (roof < 0.25) fill("M${n(x + bw * 0.2)} ${n(y)}L${n(x + bw / 2)} ${n(y - 22)}L${n(x + bw * 0.8)} ${n(y)}Z", c)
                else if (roof < 0.5) rect(c, x + bw / 2 - 1, y - 28, 2.0, 28.0)
                else if (roof < 0.65) fill("M${n(x + bw * 0.15)} ${n(y)}A${n(bw * 0.35)} ${n(bw * 0.35)} 0 0 1 ${n(x + bw * 0.85)} ${n(y)}Z", c)
                if (lit != null) {
                    var wy = y + 9
                    while (wy < h) {
                        var wx = x + 6
                        while (wx < x + bw - 7) { if (r() < 0.42) rect(lit, wx, wy, 4.5, 6.0, (0.45 + r() * 0.55).toFloat()); wx += 9 }
                        wy += 12
                    }
                }
                x += bw
            }
        }
        row(650.0, 60.0, 200.0, rgb(0x8A3F74).copy(alpha = 0.55f), null)
        row(730.0, 60.0, 210.0, rgb(0x4B2A63).copy(alpha = 0.92f), rgb(0xFFC98A))
        row(820.0, 50.0, 190.0, rgb(0x1E1640), rgb(0xFFD98F))
    }

    fun dawn() {
        val r = Dice(5)
        shade(0f to rgb(0xFFE1C4), 0.3f to rgb(0xFFC9A8), 0.55f to rgb(0xF6B7A6), 1f to rgb(0xC9D8D6))
        glow(120.0, 250.0, 190.0, rgb(0xFFF7E0), rgb(0xFFE7BE).copy(alpha = 0f)); dot(120.0, 250.0, 50.0, rgb(0xFFF6DD))
        val mist = rgb(0xFFF1E2)
        listOf(
            listOf(330.0, 44.0, 11.0, 0.4, 0.6) to 0xE9A99AL, listOf(420.0, 42.0, 12.0, 1.9, 0.65) to 0xC98F93L, listOf(510.0, 38.0, 13.0, 3.3, 0.75) to 0x94828FL,
            listOf(600.0, 36.0, 11.0, 4.4, 0.85) to 0x637585L, listOf(700.0, 30.0, 10.0, 5.8, 0.95) to 0x3D5F6BL, listOf(785.0, 24.0, 8.0, 7.1, 1.0) to 0x23454FL,
        ).forEachIndexed { i, (v, c) ->
            val y = v[0] + drop
            hill(y, v[1], v[2], v[3], rgb(c), v[4].toFloat())
            if (i < 5) shade(0f to mist.copy(alpha = 0f), 0.55f to mist.copy(alpha = 0.30f), 1f to mist.copy(alpha = 0f), y = y + 10, rh = 120.0)
        }
        for ((x, y, k) in listOf(Triple(250.0, 150.0, 1.0), Triple(285.0, 172.0, 0.75), Triple(226.0, 186.0, 0.65), Triple(310.0, 140.0, 0.6)))
            line("M${n(x - 13 * k)} ${n(y - 5 * k)}Q${n(x - 6 * k)} ${n(y - 9 * k)} ${n(x)} ${n(y)}Q${n(x + 6 * k)} ${n(y - 9 * k)} ${n(x + 13 * k)} ${n(y - 5 * k)}", rgb(0x6A5560), 2 * k, cap = StrokeCap.Round)
        repeat((22 * w / 400).toInt()) { i ->
            val x = i * 19 + r() * 9; val high = 22 + r() * 34; val y = h - 52 + sin(x / 88 + 7.1) * 24 * 0.3 + r() * 16
            for (k in 0..2) fill("M${n(x)} ${n(y - high + k * high * 0.24)}l${n(high * 0.13 * (k + 1))} ${n(high * 0.42)}h${n(-high * 0.26 * (k + 1))}Z", rgb(0x16343D))
        }
    }

    fun blockPrint() {
        val ink = rgb(0x23407A); val red = rgb(0xB5452F); val cloth = rgb(0xF7F0E1)
        rect(cloth)
        val petal = path("M0 -5C6 -10 5.5 -18 0 -23C-5.5 -18 -6 -10 0 -5Z")
        val leaves = path("M0 40C8 36 13 28 13 24C6 25 1 31 0 40ZM0 45C-8 41 -13 33 -13 29C-6 30 -1 36 0 45Z")
        val stem = path("M0 25Q2 36 0 48")
        fun flower(x: Double, y: Double) = at(x, y, size = 0.72) {
            for (i in 0..7) at(0.0, 0.0, i * 45.0) { s.drawPath(petal, ink); dot(0.0, -27.5, 1.7, red) }
            dot(0.0, 0.0, 4.6, red)
            s.drawPath(stem, ink, style = Stroke(1.8f)); s.drawPath(leaves, ink)
        }
        var row = 0
        var y = -6.0
        while (y < h + 40) {
            var x = if (row % 2 != 0) 0.0 else 40.0
            while (x <= w + 40) {
                flower(x, y)
                fill("M${n(x + 40)} ${n(y - 3)}l4 4l-4 4l-4 -4Z", red, 0.75f)
                x += 80
            }
            y += 62; row++
        }
        val b = h - 24
        rect(ink, 0.0, b, w, 24.0)
        var x = 0.0
        while (x < w) { fill("M${n(x)} ${n(b)}l10 -11l10 11Z", ink); dot(x + 10, b + 12, 3.4, cloth); x += 20 }
    }

    fun waves() {
        shade(0f to rgb(0xE6F4F1), 0.35f to rgb(0xBFE2E0), 1f to rgb(0x1F6F86))
        val sun = w - 100
        dot(sun, 150.0, 62.0, rgb(0xF2654C), 0.92f)
        val foam = rgb(0xF4E3B8); val rad = 44.0
        var row = 0
        var y = 250.0
        while (y < h + rad) {
            val t = min(1.0, (y - 250) / (h - 250)).toFloat()
            fun mix(a: Int, b: Int) = (a + (b - a) * t) / 255f
            val base = Color(mix(150, 18), mix(208, 80), mix(208, 108)); val dark = Color(mix(96, 10), mix(170, 52), mix(180, 80))
            var x = if (row % 2 != 0) 0.0 else rad
            while (x <= w + rad) {
                dot(x, y + rad, rad, base); ring(x, y + rad, rad, foam, 1.8)
                ring(x, y + rad, rad * 0.78, dark, 3.0, 0.9f); ring(x, y + rad, rad * 0.56, foam, 1.4, 0.9f); ring(x, y + rad, rad * 0.34, dark, 3.0, 0.9f)
                x += rad * 2
            }
            y += rad / 2; row++
        }
        fill("M-10 214q34 -26 74 -14q18 -30 54 -20q30 -18 52 10q26 2 30 24Z", Color.White, 0.9f)
        fill("M${n(sun - 50)} 80q20 -20 46 -8q22 -16 44 4q22 2 26 20h-116Z", Color.White, 0.75f)
    }

    fun pop() {
        val r = Dice(21)
        val e = w - 400
        rect(rgb(0xFFF4F0))
        dot(350 + e, 90.0, 120.0, rgb(0xFFD9CF)); dot(20.0, 430.0, 110.0, rgb(0xDDF3EE)); dot(380 + e, 640.0, 130.0, rgb(0xE2E4FF)); dot(60.0, 830 + drop, 100.0, rgb(0xFFECC4))
        val colors = longArrayOf(0xFF7A6B, 0xFFC24B, 0x4CC3B0, 0x6C7BFF, 0xF49AC1)
        val wanted = (46 * w * h / (400 * 868)).toInt()
        val points = mutableListOf<Pair<Double, Double>>()
        var tries = 0
        while (points.size < wanted && tries++ < wanted * 87) {
            val x = r() * w; val y = r() * h
            if (points.all { (a, b) -> hypot(a - x, b - y) > 58 }) points += x to y
        }
        points.forEachIndexed { i, (x, y) ->
            val c = rgb(colors[i % 5]); val turn = r() * 360; val size = 0.8 + r() * 0.6
            at(x, y, turn, size) {
                when (i % 6) {
                    0 -> ring(0.0, 0.0, 11.0, c, 6.0)
                    1 -> line("M-22 0q5.5 -13 11 0t11 0t11 0t11 0", c, 5.0, cap = StrokeCap.Round)
                    2 -> fill("M0 -14L13 9L-13 9Z", c)
                    3 -> fill("M-14 0A14 14 0 0 1 14 0Z", c)
                    4 -> for (a in 0..2) for (b in 0..2) dot(a * 9.0 - 9, b * 9.0 - 9, 2.3, c)
                    else -> line("M-11 0H11M0 -11V11", c, 6.0, cap = StrokeCap.Round)
                }
            }
        }
    }

    fun gold() {
        val r = Dice(9)
        s.drawRect(Brush.linearGradient(0f to rgb(0x16171C), 0.5f to rgb(0x1E1C24), 1f to rgb(0x121317), start = Offset.Zero, end = Offset(w.toFloat(), h.toFloat())), Offset.Zero, Size(w.toFloat(), h.toFloat()))
        val e = w - 400
        for ((at, count, step) in listOf(Triple(330 + e to 130.0, 17, 17), Triple(40.0 to 520.0, 17, 18), Triple(360 + e to 780 + drop, 13, 17))) {
            val (cx, cy) = at
            val p = DoubleArray(3) { r() * 6 }
            for (i in 1..count) {
                val d = StringBuilder()
                for (a in 0..360 step 5) {
                    val t = a * PI / 180
                    val q = i * step * (1 + 0.20 * sin(2 * t + p[0]) + 0.10 * sin(3 * t + p[1] + i * 0.06) + 0.05 * sin(5 * t + p[2] + i * 0.1))
                    d.append(if (d.isEmpty()) "M" else "L").append("${n(cx + cos(t) * q * 1.15)} ${n(cy + sin(t) * q)}")
                }
                val line = path("${d}Z"); val b = line.getBounds()
                s.drawPath(
                    line, Brush.linearGradient(0f to rgb(0xF3D88F), 0.5f to rgb(0xB98A3A), 1f to rgb(0xF0CF84), start = b.topLeft, end = b.bottomRight),
                    max(0.10, 0.62 - i * 0.032).toFloat(), Stroke(if (i % 5 != 0) 0.8f else 1.7f),
                )
            }
        }
    }

    /** A line that shines like metal: light at both ends, dark in the middle. */
    private fun metal(d: String, light: Long, dark: Long, width: Double, alpha: Double, cap: StrokeCap = StrokeCap.Butt) {
        val p = path(d); val b = p.getBounds()
        s.drawPath(p, Brush.linearGradient(0f to rgb(light), 0.5f to rgb(dark), 1f to rgb(light), start = b.topLeft, end = b.bottomRight), alpha.toFloat(), Stroke(width.toFloat(), cap = cap))
    }

    private fun slant(a: Long, b: Long, c: Long) =
        s.drawRect(Brush.linearGradient(0f to rgb(a), 0.5f to rgb(b), 1f to rgb(c), start = Offset.Zero, end = Offset(w.toFloat(), h.toFloat())), Offset.Zero, Size(w.toFloat(), h.toFloat()))

    /** Part of a circle around ([x], [y]) as a path; degrees run clockwise from the right. */
    private fun arc(x: Double, y: Double, r: Double, from: Double, to: Double): String {
        fun at(deg: Double) = "${n(x + r * cos(deg * PI / 180))} ${n(y + r * sin(deg * PI / 180))}"
        return "M${at(from)}A${n(r)} ${n(r)} 0 ${if (to - from > 180) 1 else 0} 1 ${at(to)}"
    }

    /** Art deco: a great fan above and below, joined by a stepped frame. */
    fun emerald() {
        slant(0x0A3329, 0x0E4234, 0x06211A)
        val m = w / 2
        glow(m, 0.0, 330.0, rgb(0x1F6E55).copy(alpha = 0.55f), rgb(0x1F6E55).copy(alpha = 0f)); glow(m, h, 330.0, rgb(0x1F6E55).copy(alpha = 0.5f), rgb(0x1F6E55).copy(alpha = 0f))
        // A quiet lattice between the fans.
        val lattice = StringBuilder()
        var x = -h
        while (x < w) { lattice.append("M${n(x)} 0L${n(x + h)} ${n(h)}M${n(x + h)} 0L${n(x)} ${n(h)}"); x += 50.0 }
        line(lattice.toString(), rgb(0xE0C27A), 0.6, 0.075f)
        fun fan(cy: Double, up: Int) = at(m, cy) {
            val light = 0xF4DF9FL; val dark = 0xA9823AL
            fun ray(deg: Double, a: Double, b: Double): String { val c = cos(deg * PI / 180); val v = sin(deg * PI / 180) * up; return "M${n(c * a)} ${n(v * a)}L${n(c * b)} ${n(v * b)}" }
            fun bow(r: Double, from: Double, to: Double) = if (up > 0) arc(0.0, 0.0, r, from, to) else arc(0.0, 0.0, r, 360 - to, 360 - from)
            for ((r, k) in listOf(64.0 to 1.6, 70.0 to 0.8, 150.0 to 0.8, 156.0 to 1.4)) metal(bow(r, 0.0, 180.0), light, dark, k, 0.6)
            for (i in 0..36) {
                val deg = i * 5.0
                val main = i % 4 == 0
                metal(ray(deg, if (i % 2 == 0) 70.0 else 156.0, if (main) 262.0 else if (i % 2 == 0) 240.0 else 226.0), light, dark, if (main) 1.5 else 0.8, if (main) 0.62 else 0.36)
                if (main) { val c = cos(deg * PI / 180); val v = sin(deg * PI / 180) * up; dot(c * 270, v * 270, 3.0, rgb(light), 0.75f) }
            }
            // A scalloped edge from one long ray to the next.
            for (i in 0 until 9) for ((far, k) in listOf(0.0 to 1.4, 9.0 to 0.7)) {
                val mid = (i * 20 + 10.0) * PI / 180; val r = 262 * cos(10 * PI / 180); val half = 262 * sin(10 * PI / 180) + far
                val deg = (i * 20 + 10.0) * up
                metal(arc(cos(mid) * r, sin(mid) * r * up, half, deg - 90, deg + 90), light, dark, k, 0.5)
            }
        }
        fan(-14.0, 1); fan(h + 14, -1)
        for ((e, k) in listOf(12.0 to 1.4, 18.0 to 0.7)) for (side in listOf(e, w - e)) {
            val i = if (side < m) 1 else -1
            metal("M${n(side + 14 * i)} 330L${n(side + 14 * i)} 344L${n(side)} 344L${n(side)} ${n(h - 344)}L${n(side + 14 * i)} ${n(h - 344)}L${n(side + 14 * i)} ${n(h - 330)}", 0xF4DF9F, 0xA9823A, k, 0.55)
        }
        for (side in listOf(15.0, w - 15)) fill("M${n(side)} ${n(h / 2 - 13)}l6 13l-6 13l-6 -13Z", rgb(0xE0C27A), 0.8f)
    }

    /** Two bands of silk, each made of fine threads that cross and part again. */
    fun rose() {
        val r = Dice(17)
        slant(0x24121C, 0x35182A, 0x150910)
        glow(w - 60, 170.0, 280.0, rgb(0xB85A72).copy(alpha = 0.42f), rgb(0xB85A72).copy(alpha = 0f)); glow(50.0, h - 170, 270.0, rgb(0x8A3552).copy(alpha = 0.5f), rgb(0x8A3552).copy(alpha = 0f))
        fun silk(y: Double, threads: Int, gap: Double, amp: Double, p: Double, twist: Double, tilt: Double) {
            for (i in 0 until threads) {
                val t = i / (threads - 1.0)
                val d = StringBuilder()
                var x = -10.0
                while (x <= w + 10) {
                    val fold = 0.18 + 0.82 * Math.abs(sin(x / 150 + p * 1.3))
                    d.append(if (d.isEmpty()) "M" else "L").append("${n(x)} ${n(y + tilt * (x - w / 2) + (i - threads / 2.0) * gap * fold + amp * sin(x / 118 + p + i * twist) + amp * 0.3 * sin(x / 53 + p * 1.7 + i * twist * 1.8))}")
                    x += 7
                }
                metal(d.toString(), 0xFBD3C4, 0xB46A78, if (i % 7 == 3) 1.5 else 0.8, 0.12 + 0.5 * sin(PI * t))
            }
        }
        silk(210.0, 38, 6.4, 58.0, 0.7, 0.045, -0.22); silk(650 + drop, 38, 6.4, 54.0, 2.5, -0.05, -0.18)
        repeat((70 * w / 400).toInt()) { dot(r() * w, r() * h, 0.5 + r() * 1.2, rgb(0xFBD3C4), (0.15 + r() * 0.5).toFloat()) }
    }

    /** The moon with its orbits, the phases below, stars joined to constellations. */
    fun celestial() {
        val r = Dice(23)
        shade(0f to rgb(0x0A1036), 0.5f to rgb(0x17235F), 1f to rgb(0x0A0F30))
        repeat((150 * w / 400).toInt()) { i -> dot(r() * w, r() * h, 0.4 + r() * 1.1, if (i % 4 == 0) rgb(0xF6E3AE) else Color.White, (0.25 + r() * 0.65).toFloat()) }
        val cx = w - 112; val cy = 168.0
        val gold = 0xF7E4B0L; val deep = 0xB98F48L
        glow(cx, cy, 170.0, rgb(0xF6E3AE).copy(alpha = 0.30f), rgb(0xF6E3AE).copy(alpha = 0f))
        for ((i, q) in listOf(66.0, 96.0, 132.0, 174.0, 222.0, 276.0).withIndex()) metal(arc(cx, cy, q, 0.0, 359.9), gold, deep, if (i % 2 == 0) 1.3 else 0.7, 0.62 - i * 0.075)
        for ((q, deg, size) in listOf(Triple(66.0, 205.0, 3.2), Triple(96.0, 118.0, 5.0), Triple(132.0, 232.0, 3.6), Triple(174.0, 152.0, 7.0), Triple(222.0, 96.0, 4.2), Triple(276.0, 128.0, 5.4))) {
            val x = cx + cos(deg * PI / 180) * q; val y = cy + sin(deg * PI / 180) * q
            dot(x, y, size, rgb(if (size > 5) 0xB9C8FF else gold))
            if (size == 7.0) at(x, y, -24.0) { s.drawOval(rgb(gold), Offset(-13f, -3.2f), Size(26f, 6.4f), 0.85f, Stroke(1.1f)) }
        }
        // The crescent: a circle without the part a second one covers.
        at(cx, cy, -32.0) { fill("M${n(-10.0)} -38.7A40 40 0 1 0 ${n(-10.0)} 38.7A44 44 0 0 1 ${n(-10.0)} -38.7Z", rgb(0xF9EBC3)) }
        // From new to full and back, just above the bar with the tabs.
        val y0 = h - 176
        for (k in -3..3) {
            val x = w / 2 + k * 50.0; val y = y0 + k * k * 4.2; val q = if (k == 0) 17.0 else 13.0
            dot(x, y, q, rgb(0x0C1238), 0.9f)
            val lit = 1 - Math.abs(k) / 3.0
            if (k == 0) dot(x, y, q, rgb(0xF9EBC3), 0.95f)
            else if (lit > 0) {
                val side = if (k < 0) 1 else 0; val bulge = q * Math.abs(1 - 2 * lit)
                fill("M${n(x)} ${n(y - q)}A${n(q)} ${n(q)} 0 0 $side ${n(x)} ${n(y + q)}A${n(max(0.1, bulge))} ${n(q)} 0 0 ${if (lit > 0.5) side else 1 - side} ${n(x)} ${n(y - q)}Z", rgb(0xF9EBC3), 0.9f)
            }
            ring(x, y, q, rgb(gold), 1.0, 0.75f)
        }
        line(arc(w / 2, y0 - 560, 640.0, 62.0, 118.0), rgb(gold), 0.8, 0.35f)
        fun stars(vararg p: Double) {
            val d = StringBuilder()
            for (i in p.indices step 2) d.append(if (i == 0) "M" else "L").append("${n(p[i])} ${n(p[i + 1])}")
            line(d.toString(), rgb(0xB9C8FF), 0.9, 0.45f)
            for (i in p.indices step 2) { glow(p[i], p[i + 1], 8.0, rgb(0xDCE4FF).copy(alpha = 0.6f), rgb(0xDCE4FF).copy(alpha = 0f)); dot(p[i], p[i + 1], 1.9, Color.White) }
        }
        stars(34.0, 392.0, 78.0, 352.0, 122.0, 378.0, 150.0, 436.0, 204.0, 452.0, 236.0, 410.0)
        val e = w - 400
        stars(258 + e, 636.0, 300 + e, 604.0, 352 + e, 622.0, 370 + e, 574.0)
    }

    /** Dark stone with silver veins that branch like lightning. */
    fun marble() {
        val r = Dice(31)
        slant(0x15161A, 0x202127, 0x0D0E10)
        repeat(9) { val x = r() * w; val y = r() * h; val q = 90 + r() * 150; glow(x, y, q, Color.White.copy(alpha = 0.055f), Color.White.copy(alpha = 0f)) }
        fun vein(x0: Double, y0: Double, dir0: Double, steps: Int, width: Double, alpha: Double, branches: Int) {
            var x = x0; var y = y0; var dir = dir0
            val d = StringBuilder("M${n(x)} ${n(y)}")
            repeat(steps) {
                dir += (r() - 0.5) * 0.75 + (dir0 - dir) * 0.14
                val far = 7 + r() * 13
                x += cos(dir) * far; y += sin(dir) * far
                d.append("L${n(x)} ${n(y)}")
                if (branches > 0 && r() < 0.17) vein(x, y, dir + (if (r() < 0.5) -1 else 1) * (0.5 + r() * 0.6), (steps * (0.25 + r() * 0.3)).toInt(), width * 0.5, alpha * 0.75, branches - 1)
            }
            // A pale haze in the stone around it.
            line(d.toString(), Color.White, width * 16, (alpha * 0.030).toFloat(), StrokeCap.Round); line(d.toString(), Color.White, width * 7, (alpha * 0.055).toFloat(), StrokeCap.Round)
            metal(d.toString(), 0xF3F6FA, 0x8E95A1, width, alpha, StrokeCap.Round)
        }
        val wide = w / 400
        vein(-10.0, 190.0, -0.42, (44 * wide).toInt(), 2.1, 0.85, 2); vein(w + 10, 250.0, 2.62, (48 * wide).toInt(), 1.5, 0.7, 2)
        vein(-10.0, 560.0 + drop * 0.6, -0.30, (44 * wide).toInt(), 1.3, 0.6, 2); vein(w + 10, 690 + drop, 2.78, (46 * wide).toInt(), 2.2, 0.85, 2)
        vein(w * 0.3, h + 10, -1.0, 34, 1.3, 0.65, 1)
    }

    /** Crystals that grow from the corners. */
    fun amethyst() {
        val r = Dice(41)
        slant(0x1A0E32, 0x2F1860, 0x120921)
        val e = w - 400
        glow(330 + e, 60.0, 260.0, rgb(0x8E5BE0).copy(alpha = 0.45f), rgb(0x8E5BE0).copy(alpha = 0f)); glow(70.0, h - 60, 300.0, rgb(0x8A46D8).copy(alpha = 0.5f), rgb(0x8A46D8).copy(alpha = 0f))
        glow(360 + e, h - 40, 220.0, rgb(0xC065C8).copy(alpha = 0.35f), rgb(0xC065C8).copy(alpha = 0f))
        fun crystal(x: Double, y: Double, turn: Double, long: Double, wide: Double, tone: Double) = at(x, y, turn) {
            fun mix(a: Long, b: Long) = lerp(rgb(a), rgb(b), tone.toFloat())
            val l = -wide / 2; val q = wide / 2; val edgeL = -wide * 0.16; val edgeR = wide * 0.22; val tip = -long; val neck = -long + wide * 0.95
            fill("M${n(l)} 0L${n(l)} ${n(neck)}L${n(edgeL)} ${n(neck + wide * 0.12)}L${n(edgeL)} 0Z", mix(0x7A4CC4, 0xB08BF0), 0.92f)
            fill("M${n(edgeL)} 0L${n(edgeL)} ${n(neck + wide * 0.12)}L${n(edgeR)} ${n(neck + wide * 0.10)}L${n(edgeR)} 0Z", mix(0x5A329E, 0x8C62DA), 0.92f)
            fill("M${n(edgeR)} 0L${n(edgeR)} ${n(neck + wide * 0.10)}L${n(q)} ${n(neck)}L${n(q)} 0Z", mix(0x331A66, 0x5C38A4), 0.92f)
            fill("M${n(l)} ${n(neck)}L0 ${n(tip)}L${n(edgeL)} ${n(neck + wide * 0.12)}Z", mix(0xA67FF0, 0xDCC6FF), 0.95f)
            fill("M${n(edgeL)} ${n(neck + wide * 0.12)}L0 ${n(tip)}L${n(edgeR)} ${n(neck + wide * 0.10)}Z", mix(0x7C52CC, 0xB693F4), 0.95f)
            fill("M${n(edgeR)} ${n(neck + wide * 0.10)}L0 ${n(tip)}L${n(q)} ${n(neck)}Z", mix(0x4A2A8C, 0x7A54C8), 0.95f)
            line("M${n(edgeL)} -4L${n(edgeL)} ${n(neck + wide * 0.12)}L0 ${n(tip)}M${n(l)} ${n(neck)}L0 ${n(tip)}", rgb(0xF0E4FF), 0.9, 0.55f)
        }
        fun cluster(x: Double, y: Double, turn: Double, spread: Double, count: Int, size: Double) {
            // The outer ones first, so the tall ones in the middle stand in front.
            for (i in (0 until count).sortedByDescending { Math.abs(it - (count - 1) / 2.0) }) {
                val t = (i - (count - 1) / 2.0) / ((count - 1) / 2.0)
                crystal(x + t * 46 * size, y + r() * 8, turn + t * spread + (r() - 0.5) * 9, (96 + (1 - Math.abs(t)) * 118 + r() * 34) * size, (24 + r() * 17) * size, r())
            }
        }
        cluster(66.0, h + 26, 14.0, 52.0, 9, 1.15); cluster(372 + e, h + 22, -20.0, 46.0, 7, 0.9); cluster(392 + e, -18.0, 206.0, 42.0, 7, 0.95)
        fun spark(x: Double, y: Double, q: Double) = fill("M${n(x)} ${n(y - q)}Q${n(x)} ${n(y)} ${n(x + q)} ${n(y)}Q${n(x)} ${n(y)} ${n(x)} ${n(y + q)}Q${n(x)} ${n(y)} ${n(x - q)} ${n(y)}Q${n(x)} ${n(y)} ${n(x)} ${n(y - q)}Z", rgb(0xF3E9FF), 0.85f)
        repeat((24 * w / 400).toInt()) { spark(r() * w, r() * h, 2.0 + r() * 5.5) }
        repeat((50 * w / 400).toInt()) { dot(r() * w, r() * h, 0.4 + r(), Color.White, (0.2 + r() * 0.5).toFloat()) }
    }
}
