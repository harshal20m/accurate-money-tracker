package com.androidwalesir.accuratemoneytracker.ui.feature.year

import android.content.res.AssetManager
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withClip
import androidx.core.graphics.withSave
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.LottieDrawable
import com.airbnb.lottie.RenderMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** The pages of the story. [poster]: the moment that shows everything, for whoever wants no animations. */
enum class YearScene(val poster: Float, val seconds: Float) {
    START(4.6f, 5.4f), YEAR(11f, 11.2f), WHERE(7f, 7.6f), DAY(6.4f, 7.6f), SHOP(7f, 7.8f), KEPT(7.6f, 8.2f), SHARE(3f, Float.MAX_VALUE);

    /** Where the coin, or what replaces it, sits when the page opens: the new page grows out of that point. */
    val fromX get() = when (this) { START, YEAR -> 157f; WHERE -> 360f; DAY -> 215f; else -> 200f }
    val fromY get() = when (this) { START, YEAR -> 415f; WHERE -> 600f; DAY -> 700f; SHOP -> 400f; KEPT -> 600f; SHARE -> 520f }
}

/** The font (with Hindi and Marathi letters) and Google's animated emojis, read once. */
class YearArt(assets: AssetManager) {
    val bold: Typeface = font(assets, 800)
    val medium: Typeface = font(assets, 600)
    private val names = assets.list("emoji").orEmpty().map { it.removeSuffix(".json") }.toSet()
    private val moving = HashMap<String, LottieDrawable>()
    private val manager = assets

    private fun font(a: AssetManager, weight: Int) =
        Typeface.Builder(a, "fonts/baloo2.ttf").setFontVariationSettings("'wght' $weight").setFallback("sans-serif").build() ?: Typeface.DEFAULT_BOLD

    // Hardware: otherwise pictures with many masks are drawn into their own (here empty) bounds and stay invisible.
    /** Reads the emojis a story needs; not on the main thread. Those without an animation are drawn as they are. */
    fun load(emojis: Collection<String>) = emojis.map(::key).distinct().filter { it in names && it !in moving }.forEach { k ->
        manager.open("emoji/$k.json").use { LottieCompositionFactory.fromJsonInputStreamSync(it, null).value }?.let { c -> moving[k] = LottieDrawable().apply { renderMode = RenderMode.HARDWARE; composition = c } }
    }

    fun moving(emoji: String): LottieDrawable? = moving[key(emoji)]

    private fun key(emoji: String) = emoji.codePoints().toArray().filter { it != 0xFE0F }.joinToString("_") { it.toString(16) }
}

private const val W = 400f
private const val H = 868f
private const val TURN = (2 * PI).toFloat()
private const val HALF = PI.toFloat()

private fun pr(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
private fun mixC(a: Int, b: Int, k: Float) = ColorUtils.blendARGB(a, b, k.coerceIn(0f, 1f))
private fun ease(k: Float) = if (k < .5f) 4 * k * k * k else 1 - (-2 * k + 2).pow(3) / 2
private fun out(k: Float) = 1 - (1 - k).pow(3)
private fun spring(k: Float) = if (k <= 0f) 0f else if (k >= 1f) 1f else 1 - exp(-6 * k) * cos(11 * k) * (1 - k * .2f)
private fun bounce(x: Float): Float {
    var k = x; val n = 7.5625f; val d = 2.75f
    return when {
        k < 1 / d -> n * k * k
        k < 2 / d -> { k -= 1.5f / d; n * k * k + .75f }
        k < 2.5f / d -> { k -= 2.25f / d; n * k * k + .9375f }
        else -> { k -= 2.625f / d; n * k * k + .984375f }
    }
}
/** Always the same "random" number for the same [s], so a picture can be drawn again. */
private fun rnd(s: Int): Float { val x = sin(s * 127.1 + 11.7) * 43758.5453; return (x - floor(x)).toFloat() }
private fun c(rgb: Long) = (0xFF000000 or rgb).toInt()
private fun Int.a(alpha: Float) = ColorUtils.setAlphaComponent(this, (alpha.coerceIn(0f, 1f) * 255).roundToInt())

private val GOLD = c(0xFFC62E)
private val NIGHT = c(0x1C1449)
private val RAYS = c(0x2A1F66)
private val WHITE = c(0xFFFFFF)
private val CREAM = c(0xFFF0D6)
private val PARTY = intArrayOf(GOLD, c(0xFF5D5D), c(0x4FD1C5), c(0xFF8FC7), c(0x8B7BFF), WHITE)

/** What the hills look like in each month. */
enum class Climate { MONSOON, COLD, WARM, SOUTH;
    companion object {
        fun of(region: String) = when (region) {
            "IN", "NP", "BD", "LK", "PK", "MM", "TH" -> MONSOON
            "AU", "NZ", "ZA", "AR", "CL", "UY" -> SOUTH
            "AE", "SA", "QA", "KW", "BH", "OM", "EG", "SG", "MY", "ID", "PH", "VN", "NG", "KE", "GH", "BR", "MX", "CO", "PE" -> WARM
            else -> COLD
        }
    }
}
private class Look(val top: Int, val low: Int, val ground: Int, val rain: Float = 0f, val snow: Float = 0f)
private val WARM_YEAR = listOf(
    Look(c(0x8FC7E8), c(0xFBE3C8), c(0x4A8F7B)), Look(c(0xA9DCEF), c(0xFDF1CF), c(0x58A06F)), Look(c(0xFFD9A0), c(0xFFF0C2), c(0x83B04A)), Look(c(0xFFC36B), c(0xFFE89A), c(0xA89A2C)),
    Look(c(0xFF9D5C), c(0xFFD98A), c(0xC98F2C)), Look(c(0x7F9BB5), c(0xB9C8CF), c(0x5F9A57), rain = .7f), Look(c(0x5D7690), c(0x93A8B5), c(0x3F8A55), rain = 1f), Look(c(0x6B8AA0), c(0xB7CFC9), c(0x3C9460), rain = .8f),
    Look(c(0x8FD0DC), c(0xE3F3D8), c(0x5FA455)), Look(c(0xFFB58A), c(0xFFE2B0), c(0xC98A3B)), Look(c(0xF2A97C), c(0xFFE0BD), c(0xB26F3C)), Look(c(0x9CC3E6), c(0xF7E4D2), c(0x4F8A86)),
)
private val COLD_YEAR = listOf(
    Look(c(0x8FB0D6), c(0xE8EFF7), c(0x7C9CBC), snow = 1f), Look(c(0xA3C2E0), c(0xF0F3F6), c(0x7FA3A8), snow = .7f), Look(c(0xA9DCEF), c(0xF4F3D9), c(0x7FA565)), Look(c(0x9BDCEB), c(0xFBEFD6), c(0x6DAF56)),
    Look(c(0x86D3EA), c(0xE9F6D2), c(0x58A84E)), Look(c(0x6FC6EC), c(0xFFF0BF), c(0x4B9F52)), Look(c(0x5DBDEB), c(0xFFE9A8), c(0x7DA83F)), Look(c(0x74C3E4), c(0xFFDE9C), c(0xA89A2C)),
    Look(c(0x97C9D9), c(0xFFE0B0), c(0xB98A35)), Look(c(0xE8A878), c(0xFFDFB0), c(0xBF6E33)), Look(c(0x9AA7B8), c(0xDAD6D2), c(0x8D7355), rain = .5f), Look(c(0x86A4CC), c(0xEDF0F5), c(0x6F92B4), snow = 1f),
)
private fun look(climate: Climate, month: Int): Look = when (climate) {
    Climate.MONSOON -> WARM_YEAR[month - 1]
    Climate.WARM -> WARM_YEAR[month - 1].let { Look(it.top, it.low, it.ground) }
    Climate.COLD -> COLD_YEAR[month - 1]
    Climate.SOUTH -> COLD_YEAR[(month + 5) % 12].let { Look(it.top, it.low, it.ground, it.rain) }
}

/**
 * Draws "Your year in money". Every page is a pure function of its time [t] in seconds, in units of a 400 x 868 phone;
 * what is wider or higher only gets more background. The preview the user chose is in ss/designs/next/year (not in Git).
 */
class YearPainter(private val s: YearStory, private val art: YearArt) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val type = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val path = Path()
    /** The visible part, in units. */
    private val v = RectF()

    /** How long a page takes; the hills need longer the more months there are. */
    fun seconds(scene: YearScene) = if (scene == YearScene.YEAR) rolled + 4f else scene.seconds
    fun poster(scene: YearScene) = if (scene == YearScene.YEAR) rolled + 3.4f else scene.poster

    private val rolled = .3f + min(6.9f, 1.2f + .5f * s.months.size)
    private val top = s.months.maxOf { it.minor }.coerceAtLeast(1)
    private val dearest = s.months.indices.maxBy { s.months[it].minor }

    /** [below]: room behind the phone's buttons, which gets only background. */
    fun draw(canvas: Canvas, scene: YearScene, t: Float, width: Float, height: Float, options: ShareOptions = ShareOptions(), picture: Boolean = false, below: Float = 0f) {
        val k = min(width / W, height / H); val ox = (width - W * k) / 2; val oy = (height - H * k) / 2
        v.set(-ox / k, -oy / k, W + ox / k, H + (oy + below) / k)
        canvas.withSave {
            translate(ox, oy); scale(k, k)
            when (scene) {
                YearScene.START -> start(this, t)
                YearScene.YEAR -> hills(this, t)
                YearScene.WHERE -> balls(this, t)
                YearScene.DAY -> day(this, t)
                YearScene.SHOP -> shop(this, t)
                YearScene.KEPT -> kept(this, t)
                YearScene.SHARE -> card(this, t, options, picture)
            }
        }
    }

    // ---- small things all pages use

    private fun Canvas.flat(color: Int) { fill.shader = null; fill.color = color; drawRect(v, fill) }
    private fun Canvas.sky(a: Int, b: Int) { fill.color = WHITE; fill.shader = LinearGradient(0f, v.top, 0f, v.bottom, a, b, Shader.TileMode.CLAMP); drawRect(v, fill); fill.shader = null }
    private fun Canvas.disc(x: Float, y: Float, r: Float, color: Int) { if (r > 0) { fill.color = color; drawCircle(x, y, r, fill) } }
    private fun Canvas.oval(x: Float, y: Float, rx: Float, ry: Float, color: Int, turn: Float = 0f) = withSave { translate(x, y); rotate(turn); fill.color = color; drawOval(-rx, -ry, rx, ry, fill) }
    private fun Canvas.box(x: Float, y: Float, w: Float, h: Float, r: Float, color: Int) { fill.color = color; drawRoundRect(x, y, x + w, y + h, r, r, fill) }
    private fun Canvas.bar(x: Float, y: Float, w: Float, h: Float, color: Int) { fill.color = color; drawRect(x, y, x + w, y + h, fill) }
    private fun Canvas.stroke(x1: Float, y1: Float, x2: Float, y2: Float, w: Float, color: Int) { line.color = color; line.strokeWidth = w; drawLine(x1, y1, x2, y2, line) }
    private fun Canvas.arc(x: Float, y: Float, r: Float, from: Float, sweep: Float, w: Float, color: Int) { line.color = color; line.strokeWidth = w; drawArc(x - r, y - r, x + r, y + r, from, sweep, false, line) }

    private fun width(text: String, size: Float, medium: Boolean = false): Float { type.typeface = if (medium) art.medium else art.bold; type.textSize = size; return type.measureText(text) }
    /** [size], or smaller so that [text] isn't wider than [max]. */
    private fun fit(text: String, size: Float, max: Float = 364f, medium: Boolean = false): Float { val w = width(text, size, medium); return if (w > max) size * max / w else size }

    private fun Canvas.text(text: String, x: Float, y: Float, size: Float, color: Int, alpha: Float = 1f, medium: Boolean = false, max: Float = 364f, align: Paint.Align = Paint.Align.CENTER) {
        if (alpha <= 0f || text.isEmpty()) return
        type.textSize = fit(text, size, max, medium); type.color = color.a(alpha); type.textAlign = align
        letters(text, 0, text.length, x, y)
    }

    /**
     * Large and tilted letters as shapes: turned a little more in each frame, they overflow the store of letters Android
     * keeps for the screen, and pieces of other ones showed up instead. Emojis have no shape, so texts with them stay texts.
     */
    private fun Canvas.letters(text: String, from: Int, to: Int, x: Float, y: Float) {
        if ((type.textSize < 40 && !tilted) || text.any { it.isSurrogate() || it.code == 0xFE0F }) return drawText(text, from, to, x, y, type)
        type.getTextPath(text, from, to, x, y, shape); drawPath(shape, type)
    }
    private val shape = Path()
    private var tilted = false

    /** Letters jump up one after the other; words where letters join each other (Hindi, Marathi). */
    private fun Canvas.pop(text: String, x: Float, y: Float, wanted: Float, color: Int, t: Float, gap: Float = .035f, max: Float = 364f) {
        if (t <= 0f) return
        val size = fit(text, wanted, max); val words = text.any { it.code in 0x0900..0x097F }
        val ends = if (words) text.indices.filter { it == text.lastIndex || text[it + 1] == ' ' }.map { it + 1 } else text.indices.filterNot { text[it].isHighSurrogate() }.map { it + 1 }
        val from = x - type.measureText(text) / 2; var before = 0; var left = 0f
        type.color = color; type.textAlign = Paint.Align.CENTER
        ends.forEachIndexed { i, end ->
            val right = type.measureText(text, 0, end); val k = spring(pr(t, i * gap * (if (words) 4 else 1), i * gap * (if (words) 4 else 1) + .75f))
            if (k > 0) withSave {
                translate(from + (left + right) / 2, y - size * .3f + (1 - k) * size * .9f); rotate((1 - k) * (if (i % 2 == 0) -28f else 28f)); scale(k, k)
                letters(text, before, end, 0f, size * .3f)
            }
            before = end; left = right
        }
    }

    private fun Canvas.emoji(emoji: String, x: Float, y: Float, size: Float, t: Float, turn: Float = 0f) {
        if (size <= 0f) return
        val d = art.moving(emoji)
        withSave {
            translate(x, y); rotate(turn)
            if (d == null) { type.typeface = Typeface.DEFAULT; type.textSize = size * .8f; type.color = WHITE; type.textAlign = Paint.Align.CENTER; val wobble = 1 + .04f * sin(t * 4); scale(wobble, 2 - wobble); drawText(emoji, 0f, size * .28f, type) }
            else {
                val comp = d.composition; val w = comp.bounds.width().toFloat()
                d.progress = (t * 1000 % comp.duration) / comp.duration
                scale(size / w, size / w); translate(-w / 2, -w / 2); d.draw(this)
            }
        }
    }

    /** The coin that travels through the whole year. [turn] spins it, [roll] (degrees) lets it roll, [squash] flattens it. */
    private fun Canvas.coin(x: Float, y: Float, r: Float, turn: Float = 0f, roll: Float = 0f, squash: Float = 1f) = withSave {
        if (r <= 0) return@withSave
        val face = cos(turn); val w = max(.08f, abs(face)); val edge = c(0xB8741A)
        translate(x, y + r * (1 - squash)); rotate(roll); scale(1 / sqrt(squash), squash)
        val side = r * .2f * sin(turn) * (if (face < 0) -1 else 1)
        withSave { translate(-side, 0f); scale(w, 1f); disc(0f, 0f, r, edge) }
        if (abs(side) > 1) bar(min(0f, -side), -r, abs(side), 2 * r, edge)
        scale(w, 1f); disc(0f, 0f, r, GOLD); disc(0f, 0f, r * .8f, c(0xF2A81D)); disc(0f, r * .04f, r * .77f, c(0xFFD257))
        text(s.symbol, 0f, r * .4f, r * 1.15f, c(0xA8650F), max = r * 1.25f)
        arc(0f, 0f, r * .9f, -155f, 57f, r * .09f, c(0xFFF3C4))
    }

    private fun Canvas.rays(x: Float, y: Float, r: Float, turn: Float, color: Int, n: Int = 14) = withSave {
        translate(x, y); rotate(turn); fill.color = color
        for (i in 0 until n) drawArc(-r, -r, r, r, i * 360f / n, 180f / n, true, fill)
    }

    private fun Canvas.confetti(t: Float, x: Float, y: Float, n: Int, power: Float = 1f) {
        if (t <= 0f || t > 6f) return
        for (i in 0 until n) {
            val a = -HALF / 2 + (rnd(i) - .5f) * 2.6f; val speed = (380 + rnd(i + 200) * 620) * power; val way = speed * (1 - exp(-1.7f * t)) / 1.7f
            val py = y + sin(a) * way + 82 * t * t; if (py > v.bottom + 20) continue
            withSave {
                translate(x + cos(a) * way + sin(t * 3 + i) * 9, py); rotate((t * (rnd(i + 5) * 8 - 4) + i) * 57f); scale(1f, cos(t * 7 + i))
                if (i % 3 != 0) bar(-5f, -3f, 10f, 6f, PARTY[i % 6]) else disc(0f, 0f, 4f, PARTY[i % 6])
            }
        }
    }

    private fun Canvas.firework(t: Float, x: Float, y: Float, color: Int, r: Float) {
        if (t !in 0f..1.5f) return
        val k = out(t / 1.5f); val a = 1 - t / 1.5f; val r0 = r * max(0f, k - .28f * a - .05f); val fall = 26 * t * t
        for (i in 0 until 18) { val w = i / 18f * TURN; stroke(x + cos(w) * r0, y + sin(w) * r0 + fall, x + cos(w) * r * k, y + sin(w) * r * k + fall, 3f, color.a(a)) }
    }

    private fun Canvas.stars(n: Int, t: Float, down: Float, alpha: Float = 1f) { for (k in 0 until n) disc(mix(v.left, v.right, rnd(k)), mix(v.top, down, rnd(k + 60)), 1 + rnd(k + 9) * 1.5f, WHITE.a(alpha * (.45f + .4f * sin(t * 3 + k)))) }

    // ---- 1: the coin falls in and becomes the zero of the year

    private fun start(g: Canvas, t: Float) = with(g) {
        flat(NIGHT); rays(200f, 415f, 900 * out(pr(t, .5f, 1.5f)), t * 7, RAYS)
        val hit = t - .52f
        withSave {
            if (hit > 0) translate(0f, exp(-hit * 7) * sin(hit * 60) * 9)
            if (hit > 0) for (i in 0 until 3) { val k = pr(hit, i * .12f, .9f + i * .12f); if (k < 1) arc(157f, 415f, 60 + 330 * out(k), 0f, 360f, 9 * (1 - k), GOLD.a((1 - k) * .8f)) }
            val digits = s.year.toString()
            listOf(70f, 157f, 243f, 330f).forEachIndexed { i, x ->
                if (i == 1 || t < .55f) return@forEachIndexed
                val d = digits[i].digitToInt(); val n = if (i == 0) 0 else i - 1; val k = out(pr(t, .55f + n * .1f, 1.5f + n * .3f)); val at = (20 + d) * k; val low = floor(at)
                withClip(x - 50, 340f, x + 50, 490f) { for (o in 0..1) text(((low.toInt() + o) % 10).toString(), x, 470 + (o - (at - low)) * 150, 160f, if (k < 1) c(0xC9BEFC) else WHITE) }
            }
            val spin = if (t < 1.35f) (1.35f - t) * 9 else max(0f, sin((t - 2.6f) * 2.4f)).pow(6) * HALF
            coin(157f, mix(v.top - 90, 418f, bounce(pr(t, 0f, 1.35f))), 47f, spin, 0f, 1 - .32f * exp(-abs(t - .5f) * 22))
        }
        pop(s.above, 200f, 318f, 58f, GOLD, t - 1.7f); pop(s.below, 200f, 560f, 66f, GOLD, t - 1.95f)
        text(s.counts, 200f, 640f, 20f, c(0xD8D0FF), pr(t, 2.7f, 3.1f), medium = true)
        text(s.leftOut, 200f, 672f, 15f, c(0xD8D0FF), pr(t, 3f, 3.4f) * .85f, medium = true)
        confetti(t - 2.1f, 200f, 470f, 110)
    }

    // ---- 2: the coin rolls over the months; the ground is as high as what was spent

    private val monthWide = 190f
    /** How high the ground is at [m] months from the first, of the space there is. */
    private fun high(m: Float): Float {
        val i = floor(m).toInt(); val f = m - floor(m); val last = s.months.lastIndex
        return mix(s.months[i.coerceIn(0, last)].minor.toFloat(), s.months[(i + 1).coerceIn(0, last)].minor.toFloat(), (1 - cos(f * HALF)) / 2) / top
    }

    private fun hills(g: Canvas, t: Float) = with(g) {
        val last = s.months.lastIndex; val m = mix(-.4f, last.toFloat(), pr(t, .3f, rolled)); val z = ease(pr(t, rolled + .1f, rolled + 1.3f))
        val i = floor(m.coerceIn(0f, last.toFloat())).toInt(); val f = m.coerceIn(0f, last.toFloat()) - i
        val a = look(s.climate, s.months[i].month); val b = look(s.climate, s.months[min(last, i + 1)].month)
        // The dearest month is a night with fireworks, and so is the look back at the end.
        val near = pr(m, dearest - .75f, dearest - .15f) * (if (dearest >= last - 1) 1f else 1 - pr(m, dearest + .5f, dearest + 1f)); val night = max(near, z)
        sky(mixC(mixC(a.top, b.top, f), c(0x1B1650), night), mixC(mixC(a.low, b.low, f), c(0x6B2F7C), night))
        val sx = mix(1f, W / ((last + 1) * monthWide), z); val sy = mix(1f, 1.15f, z); val cam = mix((m + .5f) * monthWide - 165, 0f, z)
        fun x(w: Float) = (w - cam) * sx
        fun y(q: Float) = 838 - high(q) * 378 * sy
        if (night > 0) stars(46, t, 430f, night)
        val way = pr(m, 0f, max(1f, last.toFloat())); disc(mix(40f, 370f, way), 430 - sin(way * HALF) * 190, 38f, mixC(c(0xFFE06B), c(0xFFF3D4), mix(a.rain, b.rain, f)).a(1 - night))
        disc(318f, 300 + (1 - night) * 200, 30f, c(0xFFF6D8).a(night))
        for (l in 0..1) {
            path.rewind(); path.moveTo(v.left, v.bottom); var px = v.left
            while (px < v.right + 10) { val q = px + cam * (.15f + l * .2f) * (1 - z); path.lineTo(px, 520 + l * 60 - 45 * sin(q * .012f + l * 2) - 22 * sin(q * .031f + l)); px += 10 }
            path.lineTo(v.right + 10, v.bottom); path.close(); fill.color = c(0x28325A).a(if (l == 0) .12f else .2f); drawPath(path, fill)
        }
        if (near > .3f || z > 0) for (k in 0 until 9) firework((t + 10 - k * .27f) % 2.4f, 50 + rnd(k + 3) * 300, 200 + rnd(k + 33) * 180, PARTY[k % 6], 60 + rnd(k) * 40)
        s.months.forEachIndexed { k, month ->
            val from = k * monthWide; val to = from + monthWide
            if (z == 0f && ((k < last && x(to) < v.left - 40) || (k > 0 && x(from) > v.right + 40))) return@forEachIndexed
            val ground = mixC(look(s.climate, month.month).ground, c(0x3A3482), night * .45f)
            path.rewind(); path.moveTo(if (k == 0) x(from) - 600 else x(from), v.bottom + 2); if (k == 0) path.lineTo(x(from) - 600, y(-.5f))
            for (q in 0..20) path.lineTo(x(from + q / 20f * monthWide) + if (q == 20) 1 else 0, y(k + q / 20f - .5f))
            val end = x(to) + if (k == last) 600 else 1
            if (k == last) path.lineTo(end, y(last + .5f)); path.lineTo(end, v.bottom + 2); path.close()
            fill.color = if (k == dearest) mixC(ground, GOLD, pr(z, .3f, .8f)) else ground; drawPath(path, fill)
            val size = mix(1f, .32f, z)
            for (j in 0..2) {
                val q = .16f + j * .31f; val tx = x(from + q * monthWide); val ty = y(k + q - .5f) + 3; if (tx < v.left - 40 || tx > v.right + 40) continue
                if ((k + j) % 3 != 0) { bar(tx - 2.5f * size, ty - 22 * size, 5 * size, 22 * size, c(0x3C2319).a(.8f)); disc(tx, ty - 34 * size, 17 * size, mixC(ground, c(0x0D2B2A), .32f)); disc(tx - 5 * size, ty - 39 * size, 9 * size, mixC(ground, WHITE, .12f)) }
                else {
                    bar(tx - 15 * size, ty - 26 * size, 30 * size, 28 * size, mixC(ground, c(0xFFF3E0), .7f))
                    path.rewind(); path.moveTo(tx - 21 * size, ty - 25 * size); path.lineTo(tx, ty - 44 * size); path.lineTo(tx + 21 * size, ty - 25 * size); path.close(); fill.color = c(0xC9502F); drawPath(path, fill)
                    bar(tx - 6 * size, ty - 18 * size, 12 * size, 11 * size, mixC(c(0x5A7F99), c(0xFFD84D), night))
                }
            }
            val column = monthWide * sx
            text(if (column < 60) month.short.take(1) else month.short, x(from + monthWide / 2), mix(min(y(k.toFloat()) + 78, 850f), 846f, z), mix(30f, 17f, z), if (z > .5f && k == dearest) c(0x3A2A00) else WHITE, .95f, max = max(12f, column - 6))
        }
        val rain = mix(a.rain, b.rain, f) * (1 - z); val snow = mix(a.snow, b.snow, f) * (1 - z)
        if (rain > .05f) for (k in 0 until 60) { val rx = mix(v.left, v.right + 30, rnd(k)); val ry = v.top + (rnd(k + 70) * v.height() + t * 900) % v.height(); stroke(rx, ry, rx - 5, ry + 17, 2f, c(0xEBF5FF).a(.55f * rain)) }
        if (snow > .05f) for (k in 0 until 60) disc(mix(v.left, v.right, rnd(k)) + sin(t * 1.5f + k) * 12, v.top + (rnd(k + 70) * v.height() + t * (50 + rnd(k + 5) * 50)) % v.height(), 2 + rnd(k + 8) * 2.5f, WHITE.a(.9f * snow))
        if (z < 1) coin(x((m + .5f) * monthWide), y(m) - 30 - abs(sin(m * 6)) * 5 - z * 300, 30 * (1 - z * .5f), 0f, m * monthWide / 30 * 57.3f)
        val ink = mixC(c(0x1D2340), WHITE, max(night, if (rain > .4f) 1f else 0f))
        val sum = if (t > rolled) s.months.sumOf { it.minor } else s.months.withIndex().sumOf { (k, x) -> (x.minor * (m + .5f - k).coerceIn(0f, 1f).toDouble()).toLong() }
        text(s.spentLabel, 200f, 112f, 21f, ink, .85f * pr(t, .2f, .6f), medium = true)
        text(s.money(sum), 200f, 172f, 60 * (1 + .12f * sin(HALF * pr(t, rolled, rolled + .4f))), ink, pr(t, .2f, .6f))
        emoji("💸", 200f, 232f, 74 * spring(pr(t, rolled + .1f, rolled + .8f)), t)
        if (z > .6f) withSave {
            val k = spring(pr(t, rolled + 1, rolled + 1.8f)); val px = x((dearest + .5f) * monthWide); val wide = max(width(s.dearest, 20f), width(s.dearestHint, 13.5f, medium = true)).coerceAtMost(330f) + 28
            val mid = px.coerceIn(10 + wide / 2, 390 - wide / 2) - px
            translate(px, y(dearest.toFloat()) - 12); scale(k, k); box(mid - wide / 2, -64f, wide, 56f, 18f, WHITE)
            path.rewind(); path.moveTo(-9f, -10f); path.lineTo(0f, 4f); path.lineTo(9f, -10f); path.close(); fill.color = WHITE; drawPath(path, fill)
            text(s.dearest, mid, -38f, 20f, RAYS, max = 330f); text(s.dearestHint, mid, -18f, 13.5f, c(0x5B5480), medium = true, max = 330f)
        }
    }

    // ---- 3: the categories fall in, each as big as its share

    private fun balls(g: Canvas, t: Float) = with(g) {
        flat(CREAM); val hit = t - 3.02f
        for (y in 0..((v.height() / 38).toInt() + 1)) for (x in 0..((v.width() / 40).toInt() + 1)) disc(v.left + x * 40 + (y % 2) * 20, v.top + y * 38, 4 + 2 * sin(t * 2 + x + y), c(0xFFE3B3))
        withSave {
            if (hit > 0) translate(0f, exp(-hit * 6) * sin(hit * 55) * 8)
            val gone = pr(t, 2.9f, 3.15f)
            if (gone < 1) withSave { translate(0f, -260 * gone * gone); pop(s.whereA, 200f, 150f, 56f, c(0x3A1642), t - .1f); pop(s.whereB, 200f, 212f, 56f, c(0xFF5A3C), t - .3f) }
            val first = s.balls.last()
            text(s.wentTo, 200f, 118f, 21f, c(0x7A5570), pr(t, 3.1f, 3.4f), medium = true)
            pop(first.name, 200f, 190f, 78f, dark(first.color, 4.5f, CREAM), t - 3.15f, .05f)
            text(s.inYear(s.money((first.minor * out(pr(t, 3.4f, 4.5f)).toDouble()).toLong())), 200f, 230f, 23f, c(0x3A1642), pr(t, 3.4f, 3.7f))
            s.balls.forEachIndexed { i, b ->
                val x = s.fall.x(t, i); val y = s.fall.y(t, i); val r = s.fall.radius[i]; val big = r * if (i == s.balls.lastIndex) 1 + .03f * sin(max(0f, t - 4) * 4) * pr(t, 4f, 5f) else 1f; val color = dark(b.color, 2.6f, WHITE)
                disc(x + 2, y + 5, big, c(0x5A283C).a(.16f)); disc(x, y, big, color); oval(x - r * .35f, y - r * .6f, r * .28f, r * .13f, WHITE.a(.45f), -34f)
                text(b.share, x, y + r * .72f, r * .4f, WHITE); if (r > 60) text(b.name, x, y - r * .5f, min(r * .23f, 20f), WHITE, max = r * 1.45f)
                emoji(b.icon, x, y - r * .02f, r * .82f, t, sin(s.fall.turn(t, i)) * 14)
            }
        }
    }

    /** [color], darkened until it can be read on (or under) [other]. */
    private fun dark(color: Int, contrast: Float, other: Int): Int { var x = color or (0xFF shl 24); var n = 0; while (ColorUtils.calculateContrast(x, other) < contrast && n++ < 14) x = mixC(x, c(0x1A0A20), .12f); return x }

    // ---- 4: calendar leaves fly away until the dearest day is left

    private fun Canvas.leaf(month: String, day: String) {
        fill.setShadowLayer(18f, 0f, 8f, 0x59000000); box(-105f, -120f, 210f, 240f, 24f, c(0xFFFAF0)); fill.clearShadowLayer()
        withClip(-105f, -120f, 105f, -54f) { box(-105f, -120f, 210f, 120f, 24f, c(0xFF4D5E)) }
        text(month, 0f, -72f, 38f, WHITE, max = 180f); text(day, 0f, 82f, 142f, c(0x2A1547))
        for (x in listOf(-55f, 55f)) box(x - 6, -136f, 12f, 32f, 6f, c(0xD9CFE8))
    }

    private fun day(g: Canvas, t: Float) = with(g) {
        sky(c(0x0D0B2E), c(0x4B1766)); stars(50, t, 700f)
        val last = s.leaves.lastIndex.coerceAtLeast(1); fun at(k: Int) = .35f + 2.35f * (min(k, last) / last.toFloat()).pow(1.7f)
        val done = t - at(last); val shown = s.leaves.indices.firstOrNull { it == s.leaves.lastIndex || at(it + 1) > t } ?: 0
        if (done > 0) for (k in 0 until 14) if (done > k * .33f) firework((done - k * .33f) % 3.2f, 40 + rnd(k + 2) * 320, 110 + rnd(k + 22) * 500, PARTY[k % 6], 80 + rnd(k) * 60)
        withSave {
            translate(200f, 400 + if (done > 0) exp(-done * 7) * sin(done * 55) * 9 else 0f); scale(1.12f, 1.12f)
            if (done > 0) for (i in 0..1) { val k = pr(done, i * .1f, .8f + i * .1f); if (k < 1) { line.color = GOLD.a(1 - k); line.strokeWidth = 10 * (1 - k); drawRoundRect(-105 - 110 * k, -120 - 110 * k, 105 + 110 * k, 120 + 110 * k, 24 + 50 * k, 24 + 50 * k, line) } }
            withSave { val e = spring(pr(t, 0f, .5f)) * if (done > 0) 1 + .18f * exp(-done * 6) * cos(done * 20) else 1f; scale(e, e); s.leaves[shown].let { leaf(it.first, it.second) } }
            for (k in max(0, shown - 12) until shown) {
                val a = (t - at(k + 1)) / .75f; if (a !in 0f..1f) continue
                val side = if (rnd(k) > .5f) 1f else -1f
                withSave { translate(side * 330 * a * (.5f + rnd(k + 4) * .6f), -520 * out(a) * (.6f + .5f * rnd(k + 8)) + 160 * a * a - 420 * a * a * a); rotate(side * a * 92); scale(1 - a * .25f, (1 - a * .25f) * cos(a * 1.45f)); s.leaves[k].let { leaf(it.first, it.second) } }
            }
        }
        text(s.dayLabel, 200f, 150f, 36f, GOLD, pr(done, .1f, .4f)); pop(s.dayAmount, 200f, 660f, 74f, WHITE, done - .25f)
        text(s.dayHint, 200f, 704f, 22f, c(0xE6D5FF), pr(done, .8f, 1.1f), medium = true)
        emoji("🤩", 322f, 268f, 104 * spring(pr(t, 3.5f, 4.3f)), t, 12f); emoji(s.dayIcon, 200f, 772f, 96 * spring(pr(t, 3.9f, 4.7f)), t)
    }

    // ---- 5: the favourite shop opens and the visits run up

    private fun Canvas.person(x: Float, y: Float, i: Int, t: Float) {
        val b = abs(sin(t * 9 + i)) * 5; val step = sin(t * 9 + i) * 8
        for (k in listOf(-1, 1)) stroke(x + k * 5, y - 20 - b, x + k * 5 + step * k, y, 6f, c(0x2B2140))
        box(x - 14, y - 58 - b, 28f, 42f, 13f, PARTY[i % 5]); disc(x, y - 70 - b, 13f, listOf(c(0xC98A5B), c(0xA86A3F), c(0xE0A878))[i % 3]); fill.color = c(0x2B1A1A); drawArc(x - 13, y - 86 - b, x + 13, y - 60 - b, 180f, 180f, true, fill)
    }

    private fun shop(g: Canvas, t: Float) = with(g) {
        val shop = s.shop ?: return@with
        sky(c(0xFF9A6B), c(0xFFD59E)); disc(200f, 205f, 118 * spring(pr(t, 0f, .9f)), c(0xFFF0C9))
        for ((x, y, w) in listOf(Triple(v.left - 5, 330f, 85f - v.left), Triple(70f, 370f, 60f), Triple(300f, 350f, 70f), Triple(352f, 300f, v.right - 347))) bar(x, y, w, 420f, c(0xE8785A))
        for (k in 0 until 14) if (rnd(k) > .35f) bar(listOf(8f, 38f, 316f, 362f, 384f)[k % 5], 345f + k / 5 * 46, 13f, 18f, c(0xFFD98A))
        bar(v.left, 690f, v.width(), v.bottom - 690, c(0x3D2A55)); bar(v.left, 690f, v.width(), 14f, c(0x54407A))
        withSave {
            val up = spring(pr(t, 0f, .8f)); scale(mix(.6f, 1f, up), max(.01f, up), 200f, 690f)
            box(46f, 330f, 308f, 360f, 14f, c(0x1F7A74)); box(66f, 440f, 268f, 250f, 6f, c(0xFFE9AD))
            for (r in 0..2) { bar(66f, 512f + r * 50, 268f, 7f, c(0xA9713C)); var x = 74f; for (i in 0 until 10) { val n = r * 10 + i; val w = 11 + rnd(n) * 9; val h = 16 + rnd(n + 40) * 16; box(x, 512 + r * 50 - h, w, h, 3f, PARTY[n * 7 % 5]); x += w + 9 } }
            val low = 690 - 250 * ease(pr(t, .9f, 1.9f))
            if (low > 440) withClip(66f, 440f, 334f, low) { bar(66f, 440f, 268f, 250f, c(0x8F9BB3)); var y = low - 12; while (y > 430) { bar(66f, y, 268f, 5f, c(0x77839C)); y -= 16 } }
            for (i in 0 until 8) { val x = 36 + i * 41f; fill.color = if (i % 2 == 1) c(0xFFF6E6) else c(0xFF4D5E); drawRect(x, 424f, x + 41, 462f, fill); drawArc(x, 441.5f, x + 41, 482.5f, 0f, 180f, true, fill) }
            box(60f, 346f, 280f, 66f, 16f, c(0x14283C)); sign(shop.name, t - 1.6f)
        }
        val n = (shop.visits * ease(pr(t, 2.3f, 5f))).roundToInt()
        for (i in 0 until min(16, shop.visits)) { val a = (t - 2.1f - i * .2f) / 1.15f; if (a in 0f..(.97f)) person(mix(if (i % 2 == 1) v.right + 40 else v.left - 40, 200f + (i % 3 - 1) * 40, a), 712f, i, t) }
        for (i in 0 until min(12, shop.visits)) { val a = (t - 3.1f - i * .2f) / .9f; if (a in 0f..1f) text("+1", 120 + rnd(i) * 160, 480 - a * 110, 30f, WHITE, 1 - a) }
        text(s.shopLabel, 200f, 74f, 25f, c(0x5A2440), pr(t, .2f, .6f))
        if (t > 2.2f) { text(n.toString(), 200f, 240f, 124 * spring(pr(t, 2.2f, 2.7f)) * (1 + if (t < 5) .06f * abs(sin(t * 16)) else 0f), c(0xF03A4C), max = 215f); text(s.visits, 200f, 276f, 32f, c(0x5A2440), max = 150f) }
        pop(s.shopJoke, 200f, 790f, 25f, c(0xFFE9AD), t - 5.1f, .02f)
        emoji("😍", 318f, 138f, 84 * spring(pr(t, 3f, 3.8f)), t, 10f)
    }

    /** The shop's name in lights, letter by letter (or at once where letters join). */
    private fun Canvas.sign(name: String, t: Float) {
        val size = fit(name, 41f, 256f); val letters = name.none { it.code > 0x024F }; val lit = if (letters) name.indices.count { val a = t - it * .09f; a > .25f || (a > 0 && sin(a * 90) > 0) } else if (t > 0) name.length else 0
        val left = 200 - width(name, size) / 2; type.textAlign = Paint.Align.LEFT; val y = 379 + size * .34f
        type.color = c(0x35506B); drawText(name, left, y, type)
        if (lit > 0) { type.color = c(0xFFD766); type.setShadowLayer(14f, 0f, 0f, c(0xFFB52E)); drawText(name, 0, lit, left, y, type); type.clearShadowLayer() }
    }

    // ---- 6: the pig eats what was kept and grows

    private fun kept(g: Canvas, t: Float) = with(g) {
        val light = c(0xFFC3D4); flat(light); for (i in 11 downTo 1) disc(200f, 520f, i * 74 + 10 * sin(t * 2 + i), if (i % 2 == 1) c(0xFFB3C9) else light)
        val coins = 22; fun land(k: Int) = 1.1f + k * .15f
        val full = land(coins - 1); val eaten = pr(t, land(0), full); val eats = t > land(0) && t < full + .15f; val grown = mix(.72f, 1.1f, out(eaten))
        val wide = if (eats) 1 + .05f * sin((t - land(0)) % .15f / .15f * HALF) else 1 + .015f * sin(t * 3); val r = 118 * grown; val cy = 540f; val here = spring(pr(t, .1f, .9f))
        withSave {
            translate(200f, cy + r); oval(0f, 12f, r * .95f * here, 15f, c(0x8C1E50).a(.2f)); scale(here * wide, here / wide); translate(0f, -r)
            val dark = c(0xE85F88); val line1 = c(0xA02C56); val ink = c(0x4A1230)
            for (d in listOf(-1f, 1f)) {
                box(d * r * .5f - r * .17f, r * .7f, r * .34f, r * .42f, r * .12f, dark)
                withSave { translate(d * r * .62f, -r * .74f); rotate(d * (20 + 6 * sin(t * 5))); path.rewind(); path.moveTo(-r * .27f, r * .22f); path.quadTo(0f, -r * .62f, r * .27f, r * .22f); path.close(); fill.color = dark; drawPath(path, fill) }
            }
            oval(0f, 0f, r * 1.08f, r, c(0xFF86A8)); oval(-r * .45f, -r * .6f, r * .28f, r * .13f, WHITE.a(.5f), -34f); box(-r * .22f, -r * .97f, r * .44f, r * .075f, 5f, line1)
            val shut = t > full + .2f || sin(t * 1.9f) > .985f
            for (d in listOf(-1f, 1f)) {
                if (shut) arc(d * r * .42f, -r * .16f, r * .11f, 180f, 180f, r * .05f, ink) else { disc(d * r * .42f, -r * .2f, r * .1f, ink); disc(d * r * .42f + r * .03f, -r * .24f, r * .035f, WHITE) }
                disc(d * r * .7f, r * .12f, r * .13f, c(0xFF3C6E).a(.35f))
            }
            oval(0f, r * .16f, r * .36f, r * .26f, c(0xFFB0C6)); for (d in listOf(-1f, 1f)) oval(d * r * .13f, r * .16f, r * .055f, r * .1f, c(0xB8325F))
            arc(0f, r * .42f, r * .2f, 14f, 152f, r * .045f, line1)
        }
        for (k in 0 until coins) { val a = (t - land(k) + .7f) / .7f; if (a < 0 || a >= 1) continue; val mouth = cy - r * .95f; coin(mix(if (rnd(k) > .5f) v.right + 30 else v.left - 30, 200f, a), mix(330 + rnd(k + 4) * 120, mouth, a) - sin(a * HALF) * 170, 21 * if (a > .85f) mix(1f, .5f, (a - .85f) / .15f) else 1f, t * 9 + k) }
        text(s.keptLabel, 200f, 118f, 28f, c(0x8A2450), pr(t, .2f, .6f)); text(s.money((s.keptMinor * eaten.toDouble()).toLong()), 200f, 188f, 66f, c(0x4A1230), pr(t, .4f, .8f))
        if (t > 4.7f) withSave { val k = spring(pr(t, 4.7f, 5.4f)); val w = min(330f, width(s.keptShare, 21f)) + 40; translate(200f, 226f); scale(k, k); box(-w / 2, -22f, w, 44f, 22f, c(0x4A1230)); text(s.keptShare, 0f, 8f, 21f, c(0xFFD9E5), max = 330f) }
        if (t > 5.2f && s.best.isNotEmpty()) withSave {
            translate(200f, 772 + (1 - spring(pr(t, 5.2f, 6f))) * 160); box(-172f, -46f, 344f, 92f, 28f, WHITE)
            text(s.best, -82f, -4f, 24f, c(0x4A1230), max = 240f, align = Paint.Align.LEFT); text(s.bestHint, -82f, 24f, 17f, c(0x8A2450), medium = true, max = 240f, align = Paint.Align.LEFT); emoji("🏆", -128f, 0f, 78 * spring(pr(t, 5.35f, 6.1f)), t)
        }
        confetti(t - 4.6f, 200f, 520f, 70, .9f)
    }

    // ---- 7: one card to share; [picture] is the still one that is sent

    private fun card(g: Canvas, t: Float, o: ShareOptions, picture: Boolean) = with(g) {
        val cy = if (picture) 434f else 366f
        tilted = !picture; sky(c(0x17103D), c(0x0C0822)); rays(200f, cy, 1000f, -t * 5.7f, c(0x8B7BFF).a(.1f))
        val turn = if (picture) 0f else (1 - out(pr(t, .1f, 1.2f))) * TURN; val tilt = if (picture) 0f else sin(t * 1.3f) * .05f; val k = if (picture) 1.17f else spring(pr(t, .1f, 1.3f))
        withSave {
            translate(200f, cy + if (picture) 0f else 5 * sin(t * 1.7f)); rotate(tilt * 34); scale(max(.03f, abs(cos(turn))) * k, k); skew(0f, tilt * .5f)
            fill.setShadowLayer(40f, 0f, 18f, 0x8C000000.toInt()); box(-160f, -262f, 320f, 524f, 34f, GOLD); fill.clearShadowLayer()
            path.rewind(); path.addRoundRect(-160f, -262f, 160f, 262f, 34f, 34f, Path.Direction.CW)
            withClip(Path(path)) {
                if (cos(turn) < 0) { bar(-160f, -262f, 320f, 524f, RAYS); coin(0f, 0f, 80f); return@withClip }
                bar(-160f, -262f, 320f, 524f, CREAM)
                withClip(-160f, -262f, 160f, -110f) {
                    bar(-160f, -262f, 320f, 152f, NIGHT); rays(0f, -186f, 330f, t * 5.7f, RAYS, 12); val d = s.year.toString()
                    text(s.my, 0f, -216f, 26f, GOLD, max = 280f); text(d.take(1), -78f, -142f, 84f, WHITE); coin(-27f, -169f, 25f, if (picture) 0f else max(0f, sin(t * 1.5f)).pow(8) * HALF); text(d.drop(2), 46f, -142f, 84f, WHITE)
                }
                val rows = s.rows(o); val step = min(77f, 318f / rows.size)
                rows.forEachIndexed { i, (label, text, color) ->
                    val q = if (picture) 1f else out(pr(t, 1.1f + i * .16f, 1.6f + i * .16f)); val y = -88 + i * step; if (q <= 0) return@forEachIndexed
                    withSave { translate((1 - q) * 60, 0f); val tone = dark(color, 4f, CREAM); box(-142f, y, 6f, step - 16, 3f, tone.a(q)); text(label, -126f, y + 17, 15f, c(0x7A5F70), q, medium = true, max = 260f, align = Paint.Align.LEFT); text(text, -126f, y + 44, 24f, tone, q, max = 262f, align = Paint.Align.LEFT) }
                }
                text(s.app, 0f, 246f, 13f, c(0x8A7082), medium = true)
                if (!picture) withSave {
                    val x = (t * .45f % 1.6f) * 900 - 500; rotate(26f)
                    fill.color = WHITE; fill.shader = LinearGradient(x, 0f, x + 150, 0f, intArrayOf(0x00FFFFFF, 0x33FF78DC, 0x8CFFFFFF.toInt(), 0x335ADCFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP); drawRect(-600f, -600f, 600f, 600f, fill); fill.shader = null
                }
            }
        }
        tilted = false
        if (picture) emoji("🥳", 368f, 150f, 92f, .8f, 14f) else emoji("🥳", 338f, 114f, 92 * spring(pr(t, 1.5f, 2.3f)), t, 14f)
    }
}
