package com.androidwalesir.accuratemoneytracker.ui.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ui.components.ChoiceSheet
import com.androidwalesir.accuratemoneytracker.ui.navigation.rememberNotificationPermission

/** "every 7 days" or "only on the due date". */
@Composable
fun loanRemindLabel(days: Int): String = if (days <= 0) stringResource(R.string.loan_remind_due) else pluralStringResource(R.plurals.loan_remind_every, days, days)

/** How often to ask about money that isn't paid back yet: the same choice in Settings, Lending and behind the bell. */
@Composable
fun LoanReminderDialog(days: Int, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    val askPermission = rememberNotificationPermission()
    ChoiceSheet(stringResource(R.string.loan_remind_title), listOf(1, 3, 7, 14, 30, 0), days, { loanRemindLabel(it).replaceFirstChar(Char::titlecase) }, { askPermission(); onSelect(it) }, onDismiss, emoji = "🤝", hint = stringResource(R.string.loan_remind_hint), columns = 2)
}
