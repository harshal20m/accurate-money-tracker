package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.AddDraft
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.AddTxForm
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.FavouriteForm
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FavouritesTest {
    private val tea = Favourite(0, "Tea", "☕", amountMinor = 2_000, currency = "INR", accountId = 1, categoryId = 5)

    @Test fun keptAsText() {
        val list = Favourites.put(Favourites.put(emptyList(), tea), tea.copy(name = "Petrol", amountMinor = null, paymentMode = "UPI", shop = true))
        assertEquals(listOf(1L, 2L), list.map { it.id })
        assertEquals(list, Favourites.fromJson(Favourites.toJson(list)))
        assertEquals(emptyList<Favourite>(), Favourites.fromJson(null))
        assertEquals(emptyList<Favourite>(), Favourites.fromJson("broken"))
        assertEquals("a newer version's extra field is no problem", 1, Favourites.fromJson(Favourites.toJson(listOf(tea)).replace("\"name\"", "\"colour\":3,\"name\"")).size)
    }

    @Test fun changingKeepsThePlaceAndTwelveAreEnough() {
        var list = (1..20).fold(emptyList<Favourite>()) { l, i -> Favourites.put(l, tea.copy(name = "Tea $i")) }
        assertEquals(Favourites.MAX, list.size)
        list = Favourites.put(list, list[3].copy(amountMinor = 2_500))
        assertEquals(2_500L, list[3].amountMinor); assertEquals(Favourites.MAX, list.size)
        val ids = list.map { it.id }.reversed()
        assertEquals(ids, Favourites.ordered(list, ids).map { it.id })
        assertEquals("one that isn't named stays", list.size, Favourites.ordered(list, ids.drop(1)).size)
    }

    private var next = 1L
    private fun entry(note: String?, minor: Long, day: Int, merchant: String? = null, category: Long? = 5, account: Long = 1, type: TransactionType = TransactionType.EXPENSE, rule: Long? = null, loan: Long? = null) = TransactionRow(
        TransactionEntity(
            id = next++, type = type, amountMinor = minor, currency = "INR", baseAmountMinor = minor, dateTime = day.toLong(), zoneId = "UTC", localDate = DayKey.of(LocalDate.of(2026, 12, day)), accountId = account,
            categoryId = category, note = note, merchant = merchant, recurringRuleId = rule, lendBorrowId = loan, createdAt = 0, updatedAt = 0,
        ),
        null, null, null, null, "Cash", null, null,
    )

    @Test fun whatIsAddedOftenIsSuggested() {
        val rows = (1..6).map { entry("Sandwich", 5_000, it, account = if (it < 5) 2 else 1) } + listOf(entry(" sandwich", 5_000, 7), entry("Sandwich", 6_000, 8)) +
            (1..3).map { entry(null, 4_000, it, merchant = "Blue Tokai") } + (1..4).map { entry(null, 1_000, it) } +
            (1..5).map { entry("Rent", 9_000, it, rule = 3) } + (1..5).map { entry("Raj", 100, it, loan = 1) } + (1..5).map { entry("Pay", 100, it, type = TransactionType.INCOME) } +
            (1..2).map { entry("Bus", 3_500, it) } + (1..5).map { entry("a long story about what was bought", 100, it) }
        val found = Favourites.often(rows, emptyList())
        assertEquals(listOf("sandwich" to 7, "" to 4, "Blue Tokai" to 3), found.map { it.favourite.name to it.times })
        assertEquals("paid from the usual account", 2L, found[0].favourite.accountId)
        assertEquals("🥪", found[0].favourite.icon)
        found[2].favourite.let { assertEquals("Blue Tokai", it.merchant); assertNull(it.note) }
        assertNull("without words it's named like its category", found[1].favourite.note)
        assertEquals("not again", listOf("", "Blue Tokai"), Favourites.often(rows, listOf(tea.copy(name = "Sandwich", amountMinor = 5_000))).map { it.favourite.name })
    }

    @Test fun picturesForEverydayWords() {
        for ((name, icon) in listOf("Tea" to "☕", "chai with Raj" to "☕", "चाय" to "☕", "Auto to office" to "🛺", "दूध" to "🥛", "Petrol" to "⛽", "steak" to "", "" to "")) assertEquals(name, icon, Favourites.iconFor(name))
        for ((name, key) in listOf("Petrol" to "fuel", "Tea" to "coffee", "Morning bus" to "public_transport", "Xyz" to null)) assertEquals(name, key, Favourites.categoryKey(name))
    }

    @Test fun anEntryBecomesAFavourite() {
        val shop = FavouriteForm.from(entry(null, 24_000, 3, merchant = "Swiggy").tx)
        assertEquals(listOf<Any?>("Swiggy", true, 24_000L, 5L, false), listOf(shop.name, shop.shop, shop.minor, shop.categoryId, shop.ask))
        assertEquals(false, FavouriteForm.from(entry("Milk", 6_000, 3, merchant = "Dairy").tx).shop)
    }

    /** Tapping "Petrol" and closing again is no entry that was begun. */
    @Test fun waitingForTheAmountIsNoDraft() {
        val form = AddTxForm(visible = true, ready = true, plainNew = true, note = "Petrol", favourite = tea)
        assertNull(AddDraft.of(form))
        assertNotNull(AddDraft.of(form.copy(expr = "5")))
    }
}
