package com.androidwalesir.accuratemoneytracker.core.crash

import android.content.Context
import android.content.Intent
import android.os.Build
import com.androidwalesir.accuratemoneytracker.BuildConfig
import java.io.File

/**
 * Crash reports that stay on the phone until the user sends one.
 *
 * When the app crashes, [install]'s handler writes a short report into the app's own files, then lets Android
 * close the app as usual. On the next start the app asks whether to send it ([pending]); sending opens the share
 * sheet, so the user picks how (email, a chat, GitHub) and sees the text first. Nothing is sent by itself.
 *
 * Privacy: a report holds the app's version, the phone's model and Android version, the time, and where in the
 * app's code it broke (exception classes and code lines). Exception messages are left out, because they can carry
 * an amount, a name or a merchant.
 */
object CrashReports {
    private const val DIR = "crashes"
    private const val KEEP = 5
    private const val MAX_FRAMES = 40

    /** Call first thing in Application.onCreate. */
    fun install(context: Context) {
        val dir = File(context.filesDir, DIR)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try { save(dir, report(error, thread.name, System.currentTimeMillis())) } catch (_: Throwable) { }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Reports not yet sent or dismissed, newest first. */
    fun pending(context: Context): List<File> =
        File(context.filesDir, DIR).listFiles { f -> f.name.endsWith(".txt") }.orEmpty().sortedByDescending { it.name }

    fun dismissAll(context: Context) = pending(context).forEach { it.delete() }

    /** The share sheet with the newest report (and how many more there were). Removes them: the user has them now. */
    fun shareIntent(context: Context, subject: String): Intent? {
        val files = pending(context).ifEmpty { return null }
        val text = files.first().readText() + if (files.size > 1) "\n(${files.size - 1} earlier crash report(s) on this phone)\n" else ""
        files.forEach { it.delete() }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, text)
        return Intent.createChooser(send, subject)
    }

    internal fun save(dir: File, text: String) {
        dir.mkdirs()
        File(dir, "crash-${System.currentTimeMillis()}.txt").writeText(text)
        dir.listFiles().orEmpty().sortedByDescending { it.name }.drop(KEEP).forEach { it.delete() }
    }

    /** The report's text: no exception messages, only classes and code lines. */
    internal fun report(error: Throwable, thread: String, time: Long): String = buildString {
        appendLine("Accurate Money Tracker crash report")
        appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), ${BuildConfig.FLAVOR}")
        appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("Time: ${java.time.Instant.ofEpochMilli(time)}")
        appendLine("Thread: $thread")
        appendLine()
        trace(error)
    }

    private fun StringBuilder.trace(error: Throwable) {
        var t: Throwable? = error
        var first = true
        val seen = HashSet<Throwable>()
        while (t != null && seen.add(t)) {
            appendLine((if (first) "" else "Caused by: ") + t.javaClass.name)
            t.stackTrace.take(MAX_FRAMES).forEach { appendLine("    at $it") }
            if (t.stackTrace.size > MAX_FRAMES) appendLine("    ... ${t.stackTrace.size - MAX_FRAMES} more")
            first = false
            t = t.cause
        }
    }
}
