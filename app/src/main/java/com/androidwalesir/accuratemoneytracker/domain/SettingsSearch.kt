package com.androidwalesir.accuratemoneytracker.domain

import java.text.Normalizer

/** Finds a setting by its name, what it says about itself, or a word people use for it. */
object SettingsSearch {
    /** What can be found: names, explanations and everyday words, each in the app's language and in English. */
    class Entry<T>(val key: T, names: List<String>, hints: List<String>, words: List<String>) {
        internal val names = names.map(::fold)
        internal val hints = hints.map(::fold)
        internal val words = words.map(::fold)
    }

    /** Says nothing about which setting is meant: "how to change the theme". */
    private val FILLERS = setOf("how", "to", "the", "a", "an", "my", "i", "do", "can", "change", "set", "setting", "settings", "turn", "on", "off", "is", "where", "of", "for", "in")

    fun words(query: String): List<String> {
        val all = fold(query).split(' ').filter { it.isNotEmpty() }
        return all.filter { it !in FILLERS }.ifEmpty { all }
    }

    /** Best first; every word has to fit. Only if nothing does, a slip of the finger is forgiven. */
    fun <T> find(query: String, entries: List<Entry<T>>): List<T> {
        val words = words(query)
        if (words.isEmpty()) return emptyList()
        return ranked(entries) { e -> words.map { rank(it, e) } }.ifEmpty { ranked(entries) { e -> words.map { if (nearly(it, e)) 0 else null } } }
    }

    private fun <T> ranked(entries: List<Entry<T>>, ranks: (Entry<T>) -> List<Int?>) =
        entries.mapNotNull { e -> ranks(e).takeIf { null !in it }?.let { r -> e.key to r.sumOf { it ?: 0 } } }.sortedBy { it.second }.map { it.first }

    private fun rank(word: String, e: Entry<*>): Int? = when {
        e.names.any { starts(it, word) } -> 0
        e.words.any { starts(it, word) } -> 1
        e.hints.any { starts(it, word) } -> 2
        // In the middle of a word only with a few letters, or "on" would be found everywhere.
        word.length >= 4 && (e.names + e.words).any { word in it } -> 3
        else -> null
    }

    private fun starts(text: String, word: String) = text.startsWith(word) || " $word" in text

    /** Short words are too close to each other: "bank" isn't "back". */
    private fun nearly(word: String, e: Entry<*>) = word.length >= 5 && (e.names + e.words).any { t -> t.split(' ').any { oneSlip(word, it) || oneSlip(word, it.take(word.length)) } }

    /** One letter wrong, missing, too many, or two swapped. */
    private fun oneSlip(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        val start = a.commonPrefixWith(b).length
        val x = a.substring(start); val y = b.substring(start)
        return x.drop(1) == y.drop(1) || x.drop(1) == y || x == y.drop(1) ||
            (x.length >= 2 && y.length >= 2 && x[0] == y[1] && x[1] == y[0] && x.drop(2) == y.drop(2))
    }

    /** Small letters without accents; in Hindi without the dot below, which many keyboards leave out. */
    private fun fold(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).filter { it !in '\u0300'..'\u036F' && it != '\u093C' }
        .lowercase(java.util.Locale.ROOT).map { if (it.isLetterOrDigit() || Character.getType(it).toByte() in MARKS) it else ' ' }.joinToString("").trim().replace(Regex(" +"), " ")

    /** Vowel signs belong to the letter before them. */
    private val MARKS = setOf(Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK)
}

/** The one suggestion on top of Settings: only what helps now, and never one after the other. */
object SettingsTips {
    enum class Tip { BACKGROUND, BACKUP, APP_LOCK }

    /** [lastBackup] in epoch millis, 0 = never; [canLock]: the phone has a screen lock to use. */
    data class State(val stopped: Boolean, val entries: Int, val lastBackup: Long, val appLock: Boolean, val canLock: Boolean)

    /** With less in the app there's little to lose or to hide. */
    const val ENOUGH = 10
    const val OLD_DAYS = 14
    /** After "Not now" none comes for a week, and the same one not for a month. */
    const val QUIET_DAYS = 7
    const val AGAIN_DAYS = 30
    private const val DAY = 86_400_000L

    fun pick(s: State, hidden: Set<String>, now: Long): Tip? {
        val at = hidden.mapNotNull { h -> h.substringAfter(':').toLongOrNull()?.let { h.substringBefore(':') to it } }.toMap()
        if (at.values.any { now - it in 0 until QUIET_DAYS * DAY }) return null
        return Tip.entries.firstOrNull { t ->
            val fits = when (t) {
                Tip.BACKGROUND -> s.stopped
                Tip.BACKUP -> s.entries >= ENOUGH && now - s.lastBackup >= OLD_DAYS * DAY
                Tip.APP_LOCK -> s.entries >= ENOUGH && !s.appLock && s.canLock
            }
            fits && at[t.name]?.let { now - it in 0 until AGAIN_DAYS * DAY } != true
        }
    }

    fun hide(tip: Tip, hidden: Set<String>, now: Long) = hidden.filterNot { it.startsWith(tip.name + ":") }.toSet() + "${tip.name}:$now"

    fun weeks(lastBackup: Long, now: Long) = ((now - lastBackup) / (7 * DAY)).toInt()
}
