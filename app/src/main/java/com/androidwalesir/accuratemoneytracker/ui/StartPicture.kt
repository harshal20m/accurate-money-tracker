package com.androidwalesir.accuratemoneytracker.ui

import android.os.SystemClock

/**
 * Keeps the start picture until the calendar has read its figures. Without it every start showed "₹0.00" for a moment, and
 * the calendar jumped when the budget came. Main thread only.
 */
object StartPicture {
    private const val MAX_MS = 1_500L
    private var waiting = false
    private var done = false
    private var firstAsked: Long? = null

    /** A new start of the activity. */
    fun reset() { waiting = false; done = false; firstAsked = null }

    /** Called while the first screen is composed, so before anything is drawn. */
    fun waitForFigures() { waiting = true }
    fun figuresAreThere() { done = true }

    /** Asked before every frame. The limit counts from the first one, because a slow phone needs a while to get there. */
    fun stays(): Boolean {
        if (!waiting || done) return false
        val now = SystemClock.uptimeMillis()
        return now - (firstAsked ?: now.also { firstAsked = it }) < MAX_MS
    }
}
