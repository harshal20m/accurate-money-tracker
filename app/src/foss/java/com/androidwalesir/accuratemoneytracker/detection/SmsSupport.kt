package com.androidwalesir.accuratemoneytracker.detection

import android.Manifest

/** foss: incoming SMS can be read directly (RECEIVE_SMS). */
object SmsSupport {
    const val AVAILABLE = true
    const val PERMISSION = Manifest.permission.RECEIVE_SMS
}
