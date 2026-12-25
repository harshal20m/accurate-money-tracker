package com.androidwalesir.accuratemoneytracker.ui.components

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerFormatter
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.locale.forDates
import com.androidwalesir.accuratemoneytracker.core.locale.localizedDate
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.FormatStyle
import java.util.Locale

/** The picker's headline as in the region; the picker itself would take the language alone. */
@OptIn(ExperimentalMaterial3Api::class)
private class RegionalDates(region: Locale) : DatePickerFormatter {
    private val own = DatePickerDefaults.dateFormatter()
    private val there = region.forDates()
    override fun formatMonthYear(monthMillis: Long?, locale: Locale) = own.formatMonthYear(monthMillis, there)
    override fun formatDate(dateMillis: Long?, locale: Locale, forContentDescription: Boolean) = own.formatDate(dateMillis, there, forContentDescription)
}

/** A single-date picker. With [onClear], also offers a "No date" button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickDialog(initial: LocalDate?, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit, onClear: (() -> Unit)? = null) {
    // rememberDatePickerState knows only the app's language: with "English" chosen it was the US way, where typing 3/12 means 12 March.
    val locale = LocalFormatting.current.locale
    val state = rememberSaveable(locale, saver = Saver<DatePickerState, Long>({ it.selectedDateMillis }, { DatePickerState(locale, it) })) {
        DatePickerState(locale, (initial ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = {
            if (onClear != null) TextButton(onClick = { onClear(); onDismiss() }) { Text(stringResource(R.string.date_none)) }
            else TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    ) { DatePicker(state, dateFormatter = remember(locale) { RegionalDates(locale) }) }
}

@Composable
fun mediumDate(d: LocalDate): String =
    localizedDate(FormatStyle.MEDIUM, LocalFormatting.current.locale).format(d)
