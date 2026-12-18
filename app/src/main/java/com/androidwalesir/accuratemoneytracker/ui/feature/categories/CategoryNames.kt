package com.androidwalesir.accuratemoneytracker.ui.feature.categories

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity

/** Built-in category keys -> translatable strings. Explicit map (not getIdentifier) so R8 keeps them. */
private val names = mapOf(
    "food" to R.string.cat_food, "groceries" to R.string.cat_groceries, "restaurants" to R.string.cat_restaurants,
    "coffee" to R.string.cat_coffee, "food_delivery" to R.string.cat_food_delivery,
    "transport" to R.string.cat_transport, "fuel" to R.string.cat_fuel, "taxi" to R.string.cat_taxi,
    "public_transport" to R.string.cat_public_transport, "shopping" to R.string.cat_shopping,
    "clothing" to R.string.cat_clothing, "electronics" to R.string.cat_electronics, "bills" to R.string.cat_bills,
    "rent" to R.string.cat_rent, "utilities" to R.string.cat_utilities, "phone_internet" to R.string.cat_phone_internet,
    "subscriptions" to R.string.cat_subscriptions, "health" to R.string.cat_health,
    "entertainment" to R.string.cat_entertainment, "education" to R.string.cat_education, "travel" to R.string.cat_travel,
    "gifts" to R.string.cat_gifts, "personal_care" to R.string.cat_personal_care, "fees_charges" to R.string.cat_fees_charges,
    "other_expense" to R.string.cat_other_expense, "emi_loans" to R.string.cat_emi_loans, "insurance" to R.string.cat_insurance,
    "salary" to R.string.cat_salary, "business" to R.string.cat_business, "interest" to R.string.cat_interest,
    "refunds" to R.string.cat_refunds, "gifts_received" to R.string.cat_gifts_received, "other_income" to R.string.cat_other_income,
)

@Composable
fun categoryName(c: CategoryEntity): String = c.nameResKey?.let(names::get)?.let { stringResource(it) } ?: c.name

fun categoryName(c: CategoryEntity, res: Resources): String = c.nameResKey?.let(names::get)?.let(res::getString) ?: c.name
