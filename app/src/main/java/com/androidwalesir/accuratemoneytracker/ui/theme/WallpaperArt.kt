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
}
