package com.androidwalesir.accuratemoneytracker.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.unit.IntOffset
import com.androidwalesir.accuratemoneytracker.data.prefs.AnimationSpeed
import com.androidwalesir.accuratemoneytracker.data.prefs.ScreenAnimation

/**
 * The screen-change animation the user picked. [forward] = opening a screen (or a tab further along),
 * false = going back. The same code drives the NavHost and the previews in Settings → Animations.
 */
class ScreenTransitions(
    private val style: ScreenAnimation, speed: AnimationSpeed, private val rtl: Boolean,
    /** With a design the screens have no background of their own: the old one is gone before the new one is clear to see. */
    private val seeThrough: Boolean = false,
) {
    private val ms = when (speed) { AnimationSpeed.FAST -> 200; AnimationSpeed.NORMAL -> 340; AnimationSpeed.RELAXED -> 600 }
    private val stiffness = when (speed) { AnimationSpeed.FAST -> Spring.StiffnessMedium; AnimationSpeed.NORMAL -> Spring.StiffnessMediumLow; AnimationSpeed.RELAXED -> Spring.StiffnessLow }

    private fun <T> ease() = tween<T>(ms, easing = FastOutSlowInEasing)
    private fun <T> bounce() = spring<T>(Spring.DampingRatioMediumBouncy, stiffness)
    private fun fadeInNow(): EnterTransition = fadeIn(if (seeThrough) tween(ms * 2 / 3, delayMillis = ms / 4, easing = FastOutSlowInEasing) else ease())
    private fun fadeOutNow(): ExitTransition = fadeOut(if (seeThrough) tween(ms / 3) else ease())
    private fun sign(forward: Boolean) = if (forward != rtl) 1 else -1

    fun enter(forward: Boolean): EnterTransition = when (style) {
        ScreenAnimation.SLIDE -> slideInHorizontally(ease<IntOffset>()) { it * sign(forward) } + fadeInNow()
        ScreenAnimation.FADE -> fadeInNow()
        ScreenAnimation.ZOOM -> scaleIn(ease(), initialScale = if (forward) 0.82f else 1.14f) + fadeInNow()
        ScreenAnimation.RISE ->
            if (forward) slideInVertically(ease<IntOffset>()) { it / 3 } + fadeInNow()
            else scaleIn(ease(), initialScale = 0.95f) + fadeInNow()
        ScreenAnimation.BOUNCE -> scaleIn(bounce(), initialScale = if (forward) 0.6f else 1.2f) + (if (seeThrough) fadeInNow() else fadeIn(tween(ms / 2)))
        ScreenAnimation.NONE -> EnterTransition.None
    }

    fun exit(forward: Boolean): ExitTransition = when (style) {
        ScreenAnimation.SLIDE -> slideOutHorizontally(ease<IntOffset>()) { -it * sign(forward) / 3 } + fadeOutNow()
        ScreenAnimation.FADE -> fadeOutNow()
        ScreenAnimation.ZOOM -> scaleOut(ease(), targetScale = if (forward) 1.14f else 0.82f) + fadeOutNow()
        ScreenAnimation.RISE ->
            if (forward) scaleOut(ease(), targetScale = 0.95f) + fadeOutNow()
            else slideOutVertically(ease<IntOffset>()) { it / 3 } + fadeOutNow()
        ScreenAnimation.BOUNCE -> scaleOut(tween(ms / 2), targetScale = if (forward) 1.1f else 0.7f) + (if (seeThrough) fadeOutNow() else fadeOut(tween(ms / 2)))
        ScreenAnimation.NONE -> ExitTransition.None
    }
}
