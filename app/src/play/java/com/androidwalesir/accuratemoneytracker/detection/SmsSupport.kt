package com.androidwalesir.accuratemoneytracker.detection

/**
 * play: no SMS permission until Play's "SMS-based money management" declaration is approved.
 * Bank SMS are still read from the SMS app's notifications (notification access).
 */
object SmsSupport {
    const val AVAILABLE = false
    const val PERMISSION = ""
}
