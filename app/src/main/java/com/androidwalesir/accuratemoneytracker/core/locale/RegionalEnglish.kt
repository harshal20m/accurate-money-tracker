package com.androidwalesir.accuratemoneytracker.core.locale

import android.icu.util.ULocale
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale

/** The regions Android knows how to write English for, about 100. Most phones never need to ask. */
private val ENGLISH_REGIONS by lazy { ULocale.getAvailableLocales().filter { it.language == "en" }.map { it.country }.toSet() }
private val KNOWN = setOf("IN", "US", "GB")

/**
 * True where Android would write English like in the US because it has none for the region: 3 December as "12/3/26" in Nepal,
 * Bangladesh or Saudi Arabia. The functions below and `MoneyFormatter` do better there.
 */
val Locale.lacksRegionalEnglish: Boolean get() = language == "en" && country.isNotEmpty() && country !in KNOWN && country !in ENGLISH_REGIONS

/** International English has the day first, as nearly everywhere outside the US. */
fun Locale.forDates(): Locale = if (lacksRegionalEnglish) Locale.Builder().setLanguage("en").setRegion("001").build() else this

/** Writes dates as usual in the region. Use this and [localizedDateTime] instead of `DateTimeFormatter.ofLocalizedDate`. */
fun localizedDate(style: FormatStyle, locale: Locale): DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(style).withLocale(locale.forDates())

fun localizedDateTime(date: FormatStyle, time: FormatStyle, locale: Locale): DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDateTime(date, time).withLocale(locale.forDates())

/** Whether a date like 3/12 starts with the day there. */
fun isDayFirst(locale: Locale): Boolean =
    DateTimeFormatterBuilder.getLocalizedDateTimePattern(FormatStyle.SHORT, null, IsoChronology.INSTANCE, locale.forDates()).let { it.indexOf('d') < it.indexOf('M') }
