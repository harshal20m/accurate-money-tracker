package com.androidwalesir.accuratemoneytracker.ui

import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.androidwalesir.accuratemoneytracker.AppIcons
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppIconsTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun entries(flags: Int) = context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName), flags)

    /** Without an entry in the manifest the app couldn't be opened. Also catches a new design without icons. */
    @Test fun everyDesignAndCurrencyHasAnIcon() {
        val all = entries(PackageManager.MATCH_DISABLED_COMPONENTS)
        val names = all.map { it.activityInfo.name }
        for (d in AppDesign.entries) for (c in listOf("INR", "USD", "EUR", "GBP", "JPY", "CNY", "KRW", "RUB", "TRY", "PHP", "NGN", "AED", "BDT"))
            assertTrue("$d $c", AppIcons.entry(d, c) in names)
        for (e in all) assertNotNull(e.activityInfo.name, context.getDrawable(e.activityInfo.iconResource))
    }

    @Test fun exactlyOneIsOnAllTheTime() {
        assertEquals(listOf(AppIcons.DEFAULT), entries(0).map { it.activityInfo.name })
        for (wanted in listOf(AppIcons.entry(AppDesign.AURORA, "INR"), AppIcons.entry(AppDesign.NONE, "INR"), AppIcons.DEFAULT)) {
            assertTrue(AppIcons.change(context, wanted))
            assertEquals(listOf(wanted), entries(0).map { it.activityInfo.name })
            assertFalse(AppIcons.change(context, wanted))
        }
    }
}
