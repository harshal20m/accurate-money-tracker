package com.androidwalesir.accuratemoneytracker.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import java.time.LocalDate

/**
 * Today, for the screens. Never keep `LocalDate.now()` in a `remember`: it stays on the day the screen was
 * opened, and the app often stays in memory over night.
 */
val LocalToday = compositionLocalOf<LocalDate> { LocalDate.now() }

/** Moves on at midnight, when the app comes back the next morning, and with the phone's clock and time zone. */
@Composable
fun rememberToday(): LocalDate {
    val context = LocalContext.current
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleStartEffect(context) {
        today = LocalDate.now()
        val clock = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { today = LocalDate.now() }
        }
        // The tick comes every minute, only while the app is on screen.
        val changes = IntentFilter(Intent.ACTION_TIME_TICK).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, clock, changes, ContextCompat.RECEIVER_NOT_EXPORTED)
        onStopOrDispose { context.unregisterReceiver(clock) }
    }
    return today
}
