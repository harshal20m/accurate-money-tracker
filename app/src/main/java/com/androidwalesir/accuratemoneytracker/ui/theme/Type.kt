package com.androidwalesir.accuratemoneytracker.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.unit.dp

// Platform font; sizes in sp so they scale to 200%.
val AppTypography = Typography()

/** Rounder corners everywhere (Material 3 Expressive): chips, cards, sheets and dialogs. */
val AppShapes = androidx.compose.material3.Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(36.dp),
)
