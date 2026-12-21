package com.androidwalesir.accuratemoneytracker

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign
import com.androidwalesir.accuratemoneytracker.ui.inAppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The app's icon follows the design (its background) and the base currency (the coin). Android can't redraw an icon,
 * so the manifest holds one start entry per version (made by tools/icons.py), and exactly one of them is enabled.
 */
object AppIcons {
    private const val CODE = "com.androidwalesir.accuratemoneytracker"
    /** Enabled in the manifest; the others are off there. */
    const val DEFAULT = "$CODE.MainActivity"

    fun symbol(currency: String): String = when (currency) {
        "INR" -> "rupee"
        "USD", "AUD", "CAD", "NZD", "SGD", "HKD", "TWD", "MXN", "ARS", "CLP", "COP", "BRL" -> "dollar"
        "EUR" -> "euro"; "GBP" -> "pound"; "JPY", "CNY" -> "yen"; "KRW" -> "won"
        "RUB" -> "ruble"; "TRY" -> "lira"; "PHP" -> "peso"; "NGN" -> "naira"
        else -> "plain"
    }

    fun entry(design: AppDesign, currency: String): String =
        symbol(currency).let { if (design == AppDesign.NONE && it == "dollar") DEFAULT else "$CODE.icon.${design.name.lowercase(java.util.Locale.ROOT)}_$it" }

    private fun enabled(context: Context): List<String> =
        context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName), 0).map { it.activityInfo.name }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var waiting: Job? = null

    fun cancel() { waiting?.cancel() }

    /**
     * Changes the icon a moment after the app was left: Android may close an app whose start entry changes. Not while
     * something else is open on top of it (choosing a backup file), because the answer would be lost.
     */
    fun changeSoon(context: Context, design: AppDesign, currency: String, onChanged: () -> Unit) {
        val app = context.applicationContext
        waiting?.cancel()
        waiting = scope.launch {
            delay(3_000)
            val busy = app.getSystemService(ActivityManager::class.java).appTasks.any { t -> t.taskInfo?.topActivity?.let { it.className != AppActivity::class.java.name } == true }
            if (!busy && change(app, entry(design, currency))) onChanged()
        }
    }

    /** True if the icon wasn't [wanted] before. */
    fun change(context: Context, wanted: String): Boolean {
        val now = enabled(context)
        if (now == listOf(wanted)) return false
        fun set(name: String, state: Int) = context.packageManager.setComponentEnabledSetting(ComponentName(context.packageName, name), state, PackageManager.DONT_KILL_APP)
        // The new one first: at no time may there be none.
        set(wanted, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        for (old in now - wanted) set(old, PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        publishShortcuts(context)
        return true
    }

    /** "Add expense" on a long press. Dynamic, so the package is right in every edition; it belongs to the enabled entry. */
    fun publishShortcuts(context: Context) {
        val c = context.inAppLanguage()
        val owner = enabled(context).firstOrNull() ?: return
        ShortcutManagerCompat.setDynamicShortcuts(
            context,
            listOf(
                ShortcutInfoCompat.Builder(c, "add_expense").setActivity(ComponentName(context.packageName, owner))
                    .setShortLabel(c.getString(R.string.shortcut_add_expense)).setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_add))
                    .setIntent(Intent(context, AppActivity::class.java).setAction(AppActivity.ACTION_ADD_EXPENSE)).build(),
            ),
        )
    }
}
