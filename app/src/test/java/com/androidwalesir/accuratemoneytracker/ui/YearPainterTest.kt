package com.androidwalesir.accuratemoneytracker.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.data.db.dao.StatRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.domain.YearReview
import com.androidwalesir.accuratemoneytracker.ui.feature.year.ShareOptions
import com.androidwalesir.accuratemoneytracker.ui.feature.year.YearArt
import com.androidwalesir.accuratemoneytracker.ui.feature.year.YearPainter
import com.androidwalesir.accuratemoneytracker.ui.feature.year.YearScene
import com.androidwalesir.accuratemoneytracker.ui.feature.year.YearStory
import java.io.File
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class YearPainterTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val inr = CurrencyCode("INR")
    private val icons = listOf("🛒", "🚌", "🛍️", "🍽️", "💡", "🏠", "🎬", "☕", "🎁", "📦")
    private val categories = icons.mapIndexed { i, e -> i + 1L to CategoryEntity(id = i + 1L, name = "Category ${i + 1}", icon = e, color = 0xFF3FAE49.toInt() + i * 5000, type = CategoryType.EXPENSE) }.toMap()
    private fun row(day: Int, minor: Long, cat: Long?, shop: String?, type: TransactionType = TransactionType.EXPENSE) = StatRow(0, type, day, minor, "INR", minor, cat, cat, 1, null, shop)
    private fun review(months: IntRange = 1..12, big: Long = 1): YearReview = YearReview.of(
        months.flatMap { m -> (1..10).map { row(20260000 + m * 100 + it, big * (12 - it) * 700_00L + m * 1000, it.toLong(), if (it == 1) "Sharma Store" else null) } + row(20260001 + m * 100, big * 90_000_00, null, null, TransactionType.INCOME) }, 2026, LocalDate.of(2026, 12, 31),
    )!!
    private fun story(r: YearReview = review(), hide: Boolean = false, locale: Locale = Locale("en", "IN")) = YearStory(r, categories, context.resources, Formatting(locale, hide), inr)
    private fun painter(s: YearStory) = YearPainter(s, YearArt(context.assets).apply { load(s.emojis) })
    private fun picture(p: YearPainter, scene: YearScene, t: Float, w: Int = 200, h: Int = 434) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { p.draw(Canvas(it), scene, t, w.toFloat(), h.toFloat()) }
    private fun Bitmap.pixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    /** Every page at many moments, also on wide and short screens: nothing breaks and no edge stays empty. */
    @Test fun drawsEveryMoment() {
        val p = painter(story())
        for (scene in YearScene.entries) for (i in 0..14) for ((w, h) in listOf(200 to 434, 200 to 356, 300 to 200)) {
            val b = picture(p, scene, i * .8f, w, h)
            assertTrue("$scene $i $w x $h", b.pixels().none { it ushr 24 != 255 })
        }
    }

    /** The moving emojis are really there: the trophy sits on the pig's page, on white. */
    @Test fun movingEmojisAreDrawn() {
        val b = picture(painter(story()), YearScene.KEPT, 7.6f, 800, 1736); val gold = (90..200).sumOf { x -> (1470..1620).count { y -> b.getPixel(x, y).let { android.graphics.Color.blue(it) < 120 && android.graphics.Color.red(it) > 180 } } }
        assertTrue("$gold", gold > 1500)
    }

    @Test fun allEmojiFilesCanBeRead() {
        val files = context.assets.list("emoji")!!.map { String(Character.toChars(it.removeSuffix(".json").toInt(16))) }
        val art = YearArt(context.assets).apply { load(files) }
        assertEquals(emptyList<String>(), files.filter { art.moving(it) == null })
    }

    /** One month, huge amounts, one category, Hindi and Marathi: no crash, and the pages without content are left out. */
    @Test fun unusualYears() {
        for (s in listOf(story(YearReview.of(List(30) { row(20261201 + it % 28, 1000L + it, it % 9L, null) }, 2026, LocalDate.of(2026, 12, 31))!!), story(review(big = 90_000)), story(locale = Locale("hi", "IN")), story(locale = Locale("mr", "IN")), story(hide = true))) { val p = painter(s); for (scene in s.scenes) { picture(p, scene, .9f); picture(p, scene, p.poster(scene)) } }
        val poor = story(YearReview.of(List(20) { row(20260301 + it, 1000, 1, null) }, 2026, LocalDate.of(2026, 12, 31))!!)
        assertFalse(YearScene.SHOP in poor.scenes || YearScene.KEPT in poor.scenes)
        painter(poor).let { p -> poor.scenes.forEach { picture(p, it, p.poster(it)) } }
    }

    /** The picture to share says no amounts and no shop unless asked, and never any while amounts are hidden. */
    @Test fun sharesOnlyWhatWasChosen() {
        val s = story()
        val plain = s.rows(ShareOptions()).joinToString { it.second }
        assertFalse(plain, "₹" in plain || "Sharma" in plain)
        val all = s.rows(ShareOptions(amounts = true, shop = true)).joinToString { it.second }
        assertTrue(all, "₹" in all && "Sharma" in all)
        val hidden = story(hide = true).rows(ShareOptions(amounts = true)).joinToString { it.second }
        assertFalse(hidden, "₹" in hidden)
    }

    /** Pictures to look at: ./gradlew testGithubDebugUnitTest --tests '*YearPainterTest.gallery*', then build/year/. */
    @Test @Config(qualifiers = "hi") fun galleryHindi() = gallery("hi", Locale("hi", "IN"))
    @Test @Config(qualifiers = "mr") fun galleryMarathi() = gallery("mr", Locale("mr", "IN"))
    private fun gallery(name: String, locale: Locale) {
        val s = story(locale = locale); val p = painter(s); val sheet = Bitmap.createBitmap(7 * 270, 586, Bitmap.Config.ARGB_8888); val c = Canvas(sheet)
        s.scenes.forEachIndexed { i, scene -> c.drawBitmap(picture(p, scene, p.poster(scene), 262, 580), i * 270f, 3f, null) }
        val f = File("build/year/$name.png").apply { parentFile!!.mkdirs() }; f.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(f.length() > 10_000)
    }
}
