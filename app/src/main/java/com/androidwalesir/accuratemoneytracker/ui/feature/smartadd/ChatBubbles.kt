package com.androidwalesir.accuratemoneytracker.ui.feature.smartadd

import com.androidwalesir.accuratemoneytracker.ui.theme.incomeColor
import com.androidwalesir.accuratemoneytracker.ui.navigation.rememberNotificationPermission
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.reminderTime
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.dateLabel
import com.androidwalesir.accuratemoneytracker.ui.components.TransactionTitle
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Button
import androidx.compose.foundation.clickable
import androidx.annotation.ArrayRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.domain.SmallTalk
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting

/** One exchange: the user's words, the short answer and, on the [last] one, tappable suggestions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChatBubbles(
    turn: ChatTurn, names: Map<Long, String>, last: Boolean, onFill: (String) -> Unit, onAsk: (String) -> Unit,
    onDecide: (Boolean) -> Unit, onOpenTx: (Long) -> Unit, onAiSettings: () -> Unit, modifier: Modifier = Modifier,
) {
    Column(modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = RoundedCornerShape(20.dp, 6.dp, 20.dp, 20.dp), color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.align(Alignment.End).widthIn(max = 300.dp),
        ) {
            Text(turn.said, Modifier.padding(horizontal = 14.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("✨", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Surface(
                shape = RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.widthIn(max = 320.dp).testTag("chat_reply"),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(replyText(turn.reply, names), style = MaterialTheme.typography.bodyMedium)
                    (turn.reply as? Reply.Entries)?.rows?.forEach { row -> EntryLine(row) { onOpenTx(row.tx.id) } }
                    if (last && turn.reply is Reply.Confirm) {
                        val askPermission = rememberNotificationPermission()
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if ((turn.reply.change as? PendingChange.SetReminder)?.on == true) askPermission()
                                    onDecide(true)
                                },
                                modifier = Modifier.testTag("chat_yes"),
                            ) { Text(stringResource(if (turn.reply.change is PendingChange.DeleteEntry) R.string.action_delete else R.string.chat_yes)) }
                            TextButton(onClick = { onDecide(false) }, modifier = Modifier.testTag("chat_no")) { Text(stringResource(R.string.chat_no)) }
                        }
                    }
                    if ((turn.reply as? Reply.Note)?.kind == NoteKind.NEEDS_AI) FilledTonalButton(onClick = onAiSettings, modifier = Modifier.testTag("chat_setup_ai")) {
                        Text("✨ " + stringResource(R.string.smart_setup_ai))
                    }
                    nudgeText(turn.nudge)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary) }
                }
            }
        }
        // Suggestions only where the user may not know what to write; in a conversation they get in the way.
        val unsure = turn.reply is Reply.Said && turn.reply.kind != SmallTalk.Kind.DISTRESS || (turn.reply as? Reply.Note)?.kind == NoteKind.NOT_HERE
        if (last && unsure) FlowRow(Modifier.fillMaxWidth().padding(start = 28.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val example = stringResource(R.string.chat_chip_example)
            SuggestionChip(onClick = { onFill(example) }, label = { Text("✏️ $example") }, modifier = Modifier.testTag("chat_chip_example"))
            listOf(
                R.string.chat_chip_today to R.string.chat_ask_today, R.string.chat_chip_week to R.string.chat_ask_week, R.string.chat_chip_month to R.string.chat_ask_month,
            ).forEach { (label, question) ->
                val q = stringResource(question)
                if (!q.equals(turn.said, ignoreCase = true)) SuggestionChip(onClick = { onAsk(q) }, label = { Text(stringResource(label)) })
            }
        }
    }
}

@Composable
private fun replyText(r: Reply, names: Map<Long, String>): String {
    val f = LocalFormatting.current.money
    return when (r) {
        is Reply.FromAi -> r.text
        Reply.AskAmount -> stringResource(R.string.chat_ask_amount)
        is Reply.Note -> stringResource(
            when (r.kind) {
                NoteKind.NOT_FOUND -> R.string.chat_not_found
                NoteKind.KEPT -> R.string.chat_kept
                NoteKind.UNDONE -> R.string.toast_undone
                NoteKind.NOTHING_TO_UNDO -> R.string.chat_nothing_to_undo
                NoteKind.NOT_HERE -> R.string.chat_not_here
                NoteKind.NO_CATEGORY -> R.string.chat_no_category
                NoteKind.TRANSFER -> R.string.chat_transfer
                NoteKind.FAILED -> R.string.chat_failed
                NoteKind.NO_ANSWER -> R.string.chat_no_answer
                NoteKind.NEEDS_AI -> R.string.chat_needs_ai
            },
        )
        is Reply.Confirm -> changeText(r.change, names, done = false)
        is Reply.Done -> changeText(r.change, names, done = true)
        is Reply.Entries -> {
            val about = listOfNotNull(r.word?.let { "“$it”" }, r.period?.let { periodText(it) }).joinToString(" ")
            if (r.count == 0) stringResource(R.string.chat_entries_none, about).replace("  ", " ").replace(" .", ".")
            else {
                val shown = pluralStringResource(R.plurals.chat_entries, r.count, r.count, about).trim()
                val sum = r.money?.let { " · " + f.format(it) }.orEmpty()
                shown + sum + if (r.count > r.rows.size) " " + stringResource(R.string.chat_entries_latest, r.rows.size) else ""
            }
        }
        is Reply.Said -> stringArrayResource(r.kind.lines()).let { it[r.variant.mod(it.size)] }
        is Reply.Balances ->
            if (r.accounts == 0) stringResource(R.string.chat_no_accounts)
            else pluralStringResource(R.plurals.chat_balance, r.accounts, r.totals.joinToString(" + ") { f.format(it) }, r.accounts)
        is Reply.Total -> {
            val period = periodText(r.period)
            val category = r.category?.let { "${it.icon} ${names[it.id] ?: it.name}".trim() } ?: r.word?.let { "“$it”" }
            val main = when {
                r.count == 0 && category != null -> stringResource(R.string.chat_none_category, category, period)
                r.count == 0 -> stringResource(if (r.income) R.string.chat_none_income else R.string.chat_none_spent, period)
                category != null -> pluralStringResource(R.plurals.chat_total_category, r.count, f.format(r.money), category, period, r.count)
                else -> pluralStringResource(if (r.income) R.plurals.chat_total_income else R.plurals.chat_total_spent, r.count, f.format(r.money), period, r.count)
            }
            val top = if (r.top != null && r.topMoney != null) stringResource(R.string.chat_top, "${r.top.icon} ${names[r.top.id] ?: r.top.name}".trim(), f.format(r.topMoney)) else null
            val left = if (r.unconverted > 0) pluralStringResource(R.plurals.chat_unconverted, r.unconverted, r.unconverted) else null
            listOfNotNull(main, top, left).joinToString(" ")
        }
    }
}

@Composable
private fun changeText(c: PendingChange, names: Map<Long, String>, done: Boolean): String {
    val f = LocalFormatting.current.money
    fun label(cat: com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity) = "${cat.icon} ${names[cat.id] ?: cat.name}".trim()
    return when (c) {
        is PendingChange.DeleteEntry -> stringResource(if (done) R.string.chat_deleted else R.string.chat_delete_ask, entryText(c.row))
        is PendingChange.ChangeEntry -> {
            val to = c.amount?.let { f.format(it) } ?: c.category?.let { label(it) } ?: c.date?.let { dateLabel(it) }.orEmpty()
            stringResource(if (done) R.string.chat_changed else R.string.chat_change_ask, entryText(c.row), to)
        }
        is PendingChange.SetBudget -> {
            val what = c.category?.let { label(it) } ?: stringResource(R.string.chat_budget_overall)
            if (done) stringResource(R.string.chat_budget_done, what, f.format(c.money))
            else if (c.before != null) stringResource(R.string.chat_budget_change, what, f.format(c.before), f.format(c.money))
            else stringResource(R.string.chat_budget_ask, what, f.format(c.money))
        }
        is PendingChange.SetReminder -> when {
            !c.on -> stringResource(if (done) R.string.chat_remind_off_done else R.string.chat_remind_off_ask)
            else -> stringResource(if (done) R.string.chat_remind_on_done else R.string.chat_remind_on_ask, reminderTime(c.minuteOfDay))
        }
    }
}

/** "Coffee, $120.00, Today". */
@Composable
private fun entryText(row: TransactionRow): String =
    listOf(TransactionTitle(row), LocalFormatting.current.money.format(Money(row.tx.amountMinor, CurrencyCode(row.tx.currency))), dateLabel(DayKey.toDate(row.tx.localDate))).joinToString(", ")

@Composable
private fun EntryLine(row: TransactionRow, onClick: () -> Unit) {
    val income = row.tx.type == TransactionType.INCOME
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp).testTag("chat_entry"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(row.categoryIcon ?: "🔁")
        Column(Modifier.weight(1f)) {
            Text(TransactionTitle(row), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(dateLabel(DayKey.toDate(row.tx.localDate)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val sign = when (row.tx.type) { TransactionType.INCOME -> "+"; TransactionType.EXPENSE -> "−"; TransactionType.TRANSFER -> "" }
        Text(
            sign + LocalFormatting.current.money.format(Money(row.tx.amountMinor, CurrencyCode(row.tx.currency))), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
            color = if (income) incomeColor() else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun nudgeText(n: Nudge?): String? = when (n) {
    null -> null
    is Nudge.Streak -> pluralStringResource(R.plurals.chat_streak, n.days, n.days)
    is Nudge.KeepStreak -> pluralStringResource(R.plurals.chat_keep_streak, n.days, n.days)
    Nudge.StartToday -> stringResource(R.string.chat_start_today)
}

@Composable
private fun periodText(p: SmallTalk.Period): String = when (p) {
    SmallTalk.Period.Today -> stringResource(R.string.chat_period_today)
    SmallTalk.Period.Yesterday -> stringResource(R.string.chat_period_yesterday)
    SmallTalk.Period.ThisWeek -> stringResource(R.string.chat_period_week)
    SmallTalk.Period.LastWeek -> stringResource(R.string.chat_period_last_week)
    SmallTalk.Period.ThisMonth -> stringResource(R.string.chat_period_month)
    SmallTalk.Period.LastMonth -> stringResource(R.string.chat_period_last_month)
    is SmallTalk.Period.LastDays -> pluralStringResource(R.plurals.chat_period_days, p.days, p.days)
}

@ArrayRes
private fun SmallTalk.Kind.lines() = when (this) {
    SmallTalk.Kind.HELLO -> R.array.chat_hello
    SmallTalk.Kind.HOW_ARE_YOU -> R.array.chat_how_are_you
    SmallTalk.Kind.THANKS -> R.array.chat_thanks
    SmallTalk.Kind.BYE -> R.array.chat_bye
    SmallTalk.Kind.WHO -> R.array.chat_who
    SmallTalk.Kind.HELP -> R.array.chat_help
    SmallTalk.Kind.JOKE -> R.array.chat_joke
    SmallTalk.Kind.BORED -> R.array.chat_bored
    SmallTalk.Kind.PRAISE -> R.array.chat_praise
    SmallTalk.Kind.NOTHING_SPENT -> R.array.chat_nothing_spent
    SmallTalk.Kind.MONEY_WORRY -> R.array.chat_money_worry
    SmallTalk.Kind.DISTRESS -> R.array.chat_distress
    SmallTalk.Kind.NUMBER_IN_WORDS -> R.array.chat_number_in_words
    SmallTalk.Kind.OTHER -> R.array.chat_other
}
