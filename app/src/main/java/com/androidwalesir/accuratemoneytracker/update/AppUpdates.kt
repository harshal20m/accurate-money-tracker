package com.androidwalesir.accuratemoneytracker.update

import com.androidwalesir.accuratemoneytracker.ui.inAppLanguage
import android.content.Context
import com.androidwalesir.accuratemoneytracker.BuildConfig
import com.androidwalesir.accuratemoneytracker.MainActivity
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.notification.Notifications
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A published version. [url] is its APK, or its page when the APK isn't there. [notes] are the lines of its list of changes. */
data class Release(val version: String, val url: String, val notes: List<String>) {
    companion object {
        const val REPO = "harshal20m/accurate-money-tracker"
        private const val PAGES = "https://github.com/$REPO/releases/"

        /** Reads GitHub's answer; null when it isn't one. Links that lead anywhere else are never used. */
        fun parse(json: String): Release? {
            val o = runCatching { Json.parseToJsonElement(json) as JsonObject }.getOrNull() ?: return null
            fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
            val version = o.str("tag_name")?.removePrefix("v")?.takeIf { numbers(it).isNotEmpty() } ?: return null
            val apk = (o["assets"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
                .firstOrNull { a -> a.str("name").orEmpty().let { it.endsWith(".apk") && "github" in it } }?.str("browser_download_url")
            val url = listOf(apk, o.str("html_url")).firstOrNull { it != null && it.startsWith(PAGES) } ?: (PAGES + "latest")
            val notes = o.str("body").orEmpty().lines().map { it.trim() }.filter { it.startsWith("- ") || it.startsWith("* ") }
                .map { it.drop(2).replace(Regex("[*_`]"), "").trim().take(160) }.filter { it.isNotEmpty() }.take(6)
            return Release(version, url, notes)
        }

        /** "0.2.10" is newer than "0.2.9-github"; endings like "-github" don't count. */
        fun isNewer(version: String, than: String): Boolean {
            val a = numbers(version); val b = numbers(than)
            for (i in 0 until maxOf(a.size, b.size)) {
                val d = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
                if (d != 0) return d > 0
            }
            return false
        }

        private fun numbers(v: String): List<Int> = Regex("^\\d+(?:\\.\\d+)*").find(v.trim())?.value?.split('.')?.mapNotNull { it.toIntOrNull() }.orEmpty()
    }
}

/**
 * Looks on GitHub for a new version of the GitHub edition (`BuildConfig.UPDATES`). A plain request for a public page;
 * nothing about the user is sent. The user downloads and installs it: the app has no right to install anything.
 */
@Singleton
class AppUpdates @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val prefs: UserPrefsRepository,
) {
    /** Remembers the newest release and returns it if it's newer than this app. Throws [IOException] when GitHub can't be reached. */
    suspend fun check(): Release? {
        val latest = withContext(Dispatchers.IO) { fetch() }
        prefs.setLatestRelease(latest, System.currentTimeMillis())
        return latest?.takeIf { Release.isNewer(it.version, BuildConfig.VERSION_NAME) }
    }

    /** The daily check: one notification per version, if notifications are allowed. The dot on Settings shows either way. */
    suspend fun checkAndTell() {
        val p = prefs.prefs.first().updates
        if (!BuildConfig.UPDATES || !p.enabled) return
        val r = check() ?: return
        if (p.notified == r.version || !Notifications.canPost(context)) return
        Notifications.post(
            context, NOTIFICATION_ID, Notifications.CH_UPDATES, context.inAppLanguage().getString(R.string.update_title, r.version), context.inAppLanguage().getString(R.string.update_notification),
            Notifications.openApp(context, MainActivity.ACTION_OPEN_UPDATE, NOTIFICATION_ID),
        )
        prefs.setUpdateNotified(r.version)
    }

    private fun fetch(): Release? {
        val c = (URL("https://api.github.com/repos/${Release.REPO}/releases/latest").openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "AccurateMoneyTracker")
        }
        try {
            return when (c.responseCode) {
                200 -> Release.parse(c.inputStream.bufferedReader().use { it.readText() }) ?: throw IOException("Unexpected answer")
                404 -> null // nothing published
                else -> throw IOException("HTTP ${c.responseCode}")
            }
        } finally {
            c.disconnect()
        }
    }

    private companion object { const val NOTIFICATION_ID = 900_001 }
}
