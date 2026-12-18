package com.androidwalesir.accuratemoneytracker.core.locale

/**
 * Seed categories. [key] maps to a translatable string in the UI until the user renames the category.
 * Icons are emoji so any icon is available without an icon library.
 */
data class CategorySeed(
    val key: String,
    val icon: String,
    val color: Int,
    val income: Boolean = false,
    val children: List<CategorySeed> = emptyList(),
)

object DefaultCategories {
    fun forRegion(region: String): List<CategorySeed> {
        val expense = mutableListOf(
            CategorySeed("food", "🍽️", 0xFFE57373.toInt(), children = listOf(
                CategorySeed("groceries", "🛒", 0xFFE57373.toInt()),
                CategorySeed("restaurants", "🍜", 0xFFE57373.toInt()),
                CategorySeed("coffee", "☕", 0xFFE57373.toInt()),
                CategorySeed("food_delivery", "🛵", 0xFFE57373.toInt()),
            )),
            CategorySeed("transport", "🚌", 0xFF64B5F6.toInt(), children = listOf(
                CategorySeed("fuel", "⛽", 0xFF64B5F6.toInt()),
                CategorySeed("taxi", "🚕", 0xFF64B5F6.toInt()),
                CategorySeed("public_transport", "🚆", 0xFF64B5F6.toInt()),
            )),
            CategorySeed("shopping", "🛍️", 0xFFBA68C8.toInt(), children = listOf(
                CategorySeed("clothing", "👕", 0xFFBA68C8.toInt()),
                CategorySeed("electronics", "💻", 0xFFBA68C8.toInt()),
            )),
            CategorySeed("bills", "🧾", 0xFFFFB74D.toInt(), children = listOf(
                CategorySeed("rent", "🏠", 0xFFFFB74D.toInt()),
                CategorySeed("utilities", "💡", 0xFFFFB74D.toInt()),
                CategorySeed("phone_internet", "📶", 0xFFFFB74D.toInt()),
                CategorySeed("subscriptions", "🔁", 0xFFFFB74D.toInt()),
            )),
            CategorySeed("health", "💊", 0xFF4DB6AC.toInt()),
            CategorySeed("entertainment", "🎬", 0xFFF06292.toInt()),
            CategorySeed("education", "📚", 0xFF7986CB.toInt()),
            CategorySeed("travel", "✈️", 0xFF4FC3F7.toInt()),
            CategorySeed("gifts", "🎁", 0xFFFF8A65.toInt()),
            CategorySeed("personal_care", "💇", 0xFFA1887F.toInt()),
            CategorySeed("fees_charges", "🏦", 0xFF90A4AE.toInt()),
            CategorySeed("other_expense", "📦", 0xFF9E9E9E.toInt()),
        )
        when (region) {
            "IN" -> expense.add(5, CategorySeed("emi_loans", "📆", 0xFF8D6E63.toInt()))
            "US", "CA" -> expense.add(5, CategorySeed("insurance", "🛡️", 0xFF8D6E63.toInt()))
        }
        val income = listOf(
            CategorySeed("salary", "💼", 0xFF81C784.toInt(), income = true),
            CategorySeed("business", "🏪", 0xFF81C784.toInt(), income = true),
            CategorySeed("interest", "📈", 0xFF81C784.toInt(), income = true),
            CategorySeed("refunds", "↩️", 0xFF81C784.toInt(), income = true),
            CategorySeed("gifts_received", "🎉", 0xFF81C784.toInt(), income = true),
            CategorySeed("other_income", "💰", 0xFF81C784.toInt(), income = true),
        )
        return expense + income
    }
}
