package com.androidwalesir.accuratemoneytracker.ui.feature.smartadd

import com.androidwalesir.accuratemoneytracker.core.locale.localizedDate
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitEvaluation
import com.androidwalesir.accuratemoneytracker.data.db.entity.RecurringMode
import com.androidwalesir.accuratemoneytracker.data.db.entity.Frequency
import com.androidwalesir.accuratemoneytracker.domain.MakeCommands
import com.androidwalesir.accuratemoneytracker.ui.components.LocalToasts
import java.time.format.FormatStyle
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import android.os.Build
import android.content.ClipData
import com.androidwalesir.accuratemoneytracker.importer.Amounts
import com.androidwalesir.accuratemoneytracker.domain.MoneyQuestions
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
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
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
            val copy = rememberCopy()
            Text(turn.said, Modifier.combinedClickable(onLongClickLabel = stringResource(R.string.chat_copy), onLongClick = { copy(turn.said) }) {}.padding(horizontal = 14.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("✨", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Surface(
                shape = RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.widthIn(max = 320.dp).testTag("chat_reply"),
            ) {
                val copy = rememberCopy()
                val whole = fullText(turn, names)
                Column(Modifier.combinedClickable(onLongClickLabel = stringResource(R.string.chat_copy), onLongClick = { copy(whole) }) {}.padding(horizontal = 14.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(replyText(turn.reply, names), style = MaterialTheme.typography.bodyMedium)
                    (turn.reply as? Reply.Facts)?.let { r ->
                        val lead = ownWords(r.lead)
                        if (lead != null) Text(
                            stringResource(R.string.fact_source), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                        )
                        r.facts.forEachIndexed { i, fact ->
                            if (fact is Fact.Tip) TipBox(factText(fact)) else if (i > 0 || lead != null) Text(factText(fact), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            when (fact) {
                                is Fact.Biggest -> fact.rows.forEach { row -> EntryLine(row) { onOpenTx(row.tx.id) } }
                                is Fact.LastTime -> EntryLine(fact.row) { onOpenTx(fact.row.tx.id) }
                                else -> {}
                            }
                        }
                        ownWords(r.words)?.let {
                            TipBox(it)
                        }
                    }
                    (turn.reply as? Reply.Entries)?.rows?.forEach { row -> EntryLine(row) { onOpenTx(row.tx.id) } }
                    ((turn.reply as? Reply.Confirm)?.change as? PendingChange.DeleteEntries)?.rows?.forEach { row -> EntryLine(row) { onOpenTx(row.tx.id) } }
                    if (last && turn.reply is Reply.Confirm) {
                        val askPermission = rememberNotificationPermission()
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if ((turn.reply.change as? PendingChange.SetReminder)?.on == true) askPermission()
                                    onDecide(true)
                                },
                                modifier = Modifier.testTag("chat_yes"),
                            ) { Text(stringResource(if (turn.reply.change is PendingChange.DeleteEntry || turn.reply.change is PendingChange.DeleteEntries) R.string.action_delete else R.string.chat_yes)) }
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
        val unsure = turn.reply is Reply.Said && turn.reply.kind != SmallTalk.Kind.DISTRESS || (turn.reply as? Reply.Note)?.kind in setOf(NoteKind.NOT_HERE, NoteKind.NO_ANSWER) || turn.reply is Reply.Help || turn.reply is Reply.Missing && turn.reply.ideas.isEmpty()
        // "Nothing on Travel. Did you mean Transport?": one tap asks the same about that.
        if (last && turn.reply is Reply.Missing && turn.reply.ideas.isNotEmpty()) FlowRow(Modifier.fillMaxWidth().padding(start = 28.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            turn.reply.ideas.forEach { idea ->
                val ask = stringResource(R.string.chat_ask_about, idea.name) + turn.reply.period?.let { " " + periodText(it) }.orEmpty()
                SuggestionChip(onClick = { onAsk(ask) }, label = { Text("${idea.icon.orEmpty()} ${idea.name}".trim()) }, modifier = Modifier.testTag("chat_idea"))
            }
        }
        if (last && unsure) FlowRow(Modifier.fillMaxWidth().padding(start = 28.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val example = stringResource(R.string.chat_chip_example)
            SuggestionChip(onClick = { onFill(example) }, label = { Text("✏️ $example") }, modifier = Modifier.testTag("chat_chip_example"))
            listOf(
                R.string.chat_chip_today to R.string.chat_ask_today, R.string.chat_chip_week to R.string.chat_ask_week, R.string.chat_chip_month to R.string.chat_ask_month,
                R.string.chat_chip_biggest to R.string.chat_ask_biggest, R.string.chat_chip_where to R.string.chat_ask_where,
                R.string.chat_chip_compare to R.string.chat_ask_compare, R.string.chat_chip_save to R.string.chat_ask_save,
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
        is Reply.Past -> if (f.hidesAmounts) maskAmounts(r.text) else r.text
        is Reply.Saved -> "✅ " + pluralStringResource(R.plurals.smart_saved, r.items.size, r.items.size) + r.items.joinToString("") { i ->
            "\n• " + (i.note ?: i.categoryId?.let { names[it] } ?: "").trim() + "  " + f.format(i.money) + i.with?.let { "  👥 $it" }.orEmpty()
        }
        is Reply.Facts -> ownWords(r.lead) ?: r.facts.first().let { if (it is Fact.Tip) stringResource(R.string.fact_nothing) else factText(it) }
        Reply.AskAmount -> stringResource(R.string.chat_ask_amount)
        is Reply.Ask -> stringResource(
            when (val m = r.make) {
                is MakeCommands.Loan -> if (r.need == MakeCommands.Need.AMOUNT) R.string.ask_how_much else if (m.lent) R.string.ask_lent_to else R.string.ask_borrowed_from
                is MakeCommands.Settle -> R.string.ask_who_paid
                is MakeCommands.Budget -> if (m.weekly) R.string.ask_budget_week else R.string.ask_budget
                is MakeCommands.Repeat -> if (r.need == MakeCommands.Need.AMOUNT) R.string.ask_how_much else R.string.ask_repeat
                is MakeCommands.Habit -> if (r.need == MakeCommands.Need.AMOUNT) R.string.ask_how_much else R.string.ask_habit
                is MakeCommands.Category -> R.string.ask_category
                is MakeCommands.Project -> R.string.ask_project
                is MakeCommands.Account -> R.string.ask_account
                is MakeCommands.Goal -> if (r.need == MakeCommands.Need.AMOUNT) R.string.ask_how_much else R.string.ask_goal
                is MakeCommands.GoalMoney -> if (r.need == MakeCommands.Need.AMOUNT) R.string.ask_how_much else R.string.ask_which_goal
                is MakeCommands.Remove -> if (m.thing == MakeCommands.Thing.LOAN) R.string.ask_remove_loan else R.string.ask_remove_habit
                MakeCommands.OneAtATime -> R.string.chat_one_loan
            },
        )
        Reply.Help -> stringArrayResource(R.array.chat_help).first()
        is Reply.Missing -> {
            val none = if (!r.known) stringResource(R.string.chat_unknown, r.word) else r.period?.let { stringResource(R.string.chat_none_category, "“${r.word}”", periodText(it)) } ?: stringResource(R.string.fact_never, "“${r.word}”")
            none + if (r.ideas.isEmpty()) "" else " " + stringResource(R.string.chat_did_you_mean)
        }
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
                NoteKind.TOO_MANY -> R.string.chat_too_many
                NoteKind.CHANGE_WHAT -> R.string.chat_change_what
                NoteKind.ONE_LOAN -> R.string.chat_one_loan
                NoteKind.NO_LOAN -> R.string.chat_no_loan
                NoteKind.TOO_MUCH -> R.string.chat_too_much
                NoteKind.NO_ACCOUNT -> R.string.chat_no_account
                NoteKind.EXISTS -> R.string.chat_exists
                NoteKind.OPEN_LOAN -> R.string.chat_open_loan
                NoteKind.NO_HABIT -> R.string.chat_no_habit
                NoteKind.NO_BUDGET -> R.string.chat_no_budget
                NoteKind.NO_GOAL -> R.string.chat_no_goal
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

/** The whole answer as text: what is copied, and what the history keeps. */
@Composable
private fun fullText(turn: ChatTurn, names: Map<Long, String>): String {
    val r = turn.reply
    val lines = mutableListOf(replyText(r, names))
    val entries = mutableListOf<TransactionRow>()
    if (r is Reply.Facts) {
        val lead = ownWords(r.lead)
        r.facts.forEachIndexed { i, fact ->
            if (fact is Fact.Tip) lines += "💡 " + factText(fact) else if (i > 0 || lead != null) lines += factText(fact)
            if (fact is Fact.Biggest) entries += fact.rows
            if (fact is Fact.LastTime) entries += fact.row
        }
        ownWords(r.words)?.let { lines += "💡 $it" }
    }
    if (r is Reply.Entries) entries += r.rows
    ((r as? Reply.Confirm)?.change as? PendingChange.DeleteEntries)?.let { entries += it.rows }
    val f = LocalFormatting.current
    // A date, not "Today": this is read again on other days.
    val day = remember(f.locale) { localizedDate(FormatStyle.MEDIUM, f.locale) }
    entries.forEach { row ->
        lines += "• " + TransactionTitle(row) + "  " + f.money.format(Money(row.tx.amountMinor, CurrencyCode(row.tx.currency))) + "  (" + day.format(DayKey.toDate(row.tx.localDate)) + ")"
    }
    return lines.joinToString("\n")
}

/** Hands the worded answer over to the history, again when it changes (a question that was decided). */
@Composable
internal fun KeepTurn(turn: ChatTurn, names: Map<Long, String>, keep: (ChatTurn, String) -> Unit) {
    if (turn.reply is Reply.Past) return
    // With its amounts even while they are hidden: they can be shown again later.
    CompositionLocalProvider(LocalFormatting provides LocalFormatting.current.copy(hideAmounts = false)) {
        val text = fullText(turn, names)
        LaunchedEffect(turn.id, text) { keep(turn, text) }
    }
}

/** Puts text on the clipboard. Android 13 and newer confirm that themselves. */
@Composable
private fun rememberCopy(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val toasts = LocalToasts.current
    val haptics = LocalHapticFeedback.current
    return { text ->
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("chat", text)))
            if (Build.VERSION.SDK_INT < 33) toasts.saved(R.string.chat_copied)
        }
    }
}

/** A model's text with its "1850 INR" written like everywhere else; nothing while amounts are hidden. */
@Composable
private fun ownWords(text: String?): String? {
    val f = LocalFormatting.current.money
    if (text == null || f.hidesAmounts) return null
    return MODEL_AMOUNT.replace(text) { m ->
        runCatching {
            val currency = CurrencyCode(m.groupValues[2])
            f.format(Money(Amounts.toMinor(m.groupValues[1].replace(",", "").toBigDecimal(), currency.minorUnits), currency))
        }.getOrDefault(m.value)
    }
}

private val MODEL_AMOUNT = Regex("(\\d[\\d,]*(?:\\.\\d+)?)\\s+([A-Z]{3})\\b")

@Composable
private fun TipBox(text: String) = Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.padding(top = 4.dp).testTag("chat_tip")) {
    Text("💡 $text", Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
}

@ArrayRes
private fun tips(key: String?) = when (key) {
    "food", "restaurants", "coffee", "food_delivery" -> R.array.tips_food
    "groceries" -> R.array.tips_groceries
    "transport", "fuel", "taxi", "public_transport" -> R.array.tips_transport
    "shopping", "clothing", "electronics", "personal_care", "gifts" -> R.array.tips_shopping
    "bills", "utilities", "phone_internet" -> R.array.tips_bills
    "subscriptions", "entertainment" -> R.array.tips_fun
    "travel" -> R.array.tips_travel
    else -> R.array.tips_general
}

@Composable
private fun factText(x: Fact): String {
    val f = LocalFormatting.current.money
    fun label(a: About) = a.icon?.let { "$it ${a.name}".trim() } ?: "“${a.name}”"
    fun positive(m: Money) = Money(kotlin.math.abs(m.minor), m.currency)
    return when (x) {
        is Fact.Compare -> {
            val diff = Money(Math.subtractExact(x.now.minor, x.before.minor), x.now.currency)
            val about = x.about?.let { " " + stringResource(R.string.fact_on, label(it)) }.orEmpty()
            stringResource(
                when {
                    diff.minor > 0 -> if (x.week) R.string.fact_more_week else R.string.fact_more_month
                    diff.minor < 0 -> if (x.week) R.string.fact_less_week else R.string.fact_less_month
                    else -> if (x.week) R.string.fact_same_week else R.string.fact_same_month
                },
                f.format(positive(diff)), about, f.format(x.now), f.format(x.before),
            )
        }
        is Fact.Grew -> stringResource(R.string.fact_grew, label(x.about), f.format(x.by))
        is Fact.Top -> stringResource(
            R.string.fact_top, periodText(x.period),
            x.items.joinToString(", ") { (a, m) -> "${label(a)} ${f.format(m)}" + if (x.total.minor > 0) " (${Math.round(m.minor * 100.0 / x.total.minor)}%)" else "" },
        )
        is Fact.Biggest -> pluralStringResource(if (x.smallest) R.plurals.fact_smallest else R.plurals.fact_biggest, x.rows.size, x.period?.let { periodText(it) } ?: stringResource(R.string.chat_period_ever), x.about?.let { " " + stringResource(R.string.fact_on, label(it)) }.orEmpty())
        is Fact.Average -> pluralStringResource(R.plurals.fact_average, x.months, f.format(x.perMonth), x.about?.let { " " + stringResource(R.string.fact_on, label(it)) }.orEmpty(), x.months)
        is Fact.LastTime -> x.about?.let { stringResource(R.string.fact_last_about, label(it), dateLabel(DayKey.toDate(x.row.tx.localDate))) } ?: stringResource(R.string.fact_last, dateLabel(DayKey.toDate(x.row.tx.localDate)))
        is Fact.Never -> stringResource(R.string.fact_never, label(x.about))
        is Fact.BudgetLeft -> {
            val what = x.about?.let { label(it) } ?: stringResource(R.string.chat_budget_overall)
            pluralStringResource(if (x.left.minor >= 0) R.plurals.fact_budget_left else R.plurals.fact_budget_over, x.days, what, f.format(positive(x.left)), f.format(x.limit), x.days)
        }
        is Fact.Bills -> {
            val items = x.items.map { (name, money, date) -> "$name ${f.format(money)} (${dateLabel(date)})" }.joinToString(", ")
            stringResource(R.string.fact_bills, items)
        }
        is Fact.Loans -> x.items.map { (name, money) -> stringResource(if (money.minor > 0) R.string.fact_owes_you else R.string.fact_you_owe, name, f.format(positive(money))) }.joinToString(" ")
        is Fact.Have -> stringResource(R.string.fact_have, x.totals.joinToString(" + ") { f.format(it) })
        is Fact.Afford -> stringResource(
            if (x.left.minor >= 0) (if (x.budget) R.string.fact_afford_budget else R.string.fact_afford_money) else (if (x.budget) R.string.fact_not_budget else R.string.fact_not_money),
            f.format(x.amount), f.format(positive(x.left)),
        )
        is Fact.Tip -> stringArrayResource(tips(x.key)).let { it[x.variant.mod(it.size)] }
        is Fact.Nothing -> stringResource(
            when (x.kind) {
                MoneyQuestions.Kind.BUDGET -> R.string.fact_no_budget
                MoneyQuestions.Kind.BILLS -> R.string.fact_no_bills
                MoneyQuestions.Kind.LOANS -> R.string.fact_no_loans
                MoneyQuestions.Kind.AVERAGE -> R.string.fact_no_average
                else -> R.string.fact_nothing
            },
        )
    }
}

@Composable
private fun changeText(c: PendingChange, names: Map<Long, String>, done: Boolean): String {
    val f = LocalFormatting.current.money
    fun label(cat: com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity) = "${cat.icon} ${names[cat.id] ?: cat.name}".trim()
    return when (c) {
        is PendingChange.DeleteEntry -> stringResource(if (done) R.string.chat_deleted else R.string.chat_delete_ask, entryText(c.row))
        is PendingChange.DeleteEntries -> pluralStringResource(if (done) R.plurals.chat_deleted_many else R.plurals.chat_delete_many, c.rows.size, c.rows.size)
        is PendingChange.ChangeEntry -> {
            val to = c.amount?.let { f.format(it) } ?: c.category?.let { label(it) } ?: c.date?.let { dateLabel(it) }.orEmpty()
            stringResource(if (done) R.string.chat_changed else R.string.chat_change_ask, entryText(c.row), to)
        }
        is PendingChange.SetBudget -> {
            val what = (c.category?.let { label(it) } ?: stringResource(R.string.chat_budget_overall)) + if (c.weekly) " (" + stringResource(R.string.freq_week) + ")" else ""
            if (done) stringResource(R.string.chat_budget_done, what, f.format(c.money))
            else if (c.before != null) stringResource(R.string.chat_budget_change, what, f.format(c.before), f.format(c.money))
            else stringResource(R.string.chat_budget_ask, what, f.format(c.money))
        }
        is NewThing.Loan -> {
            val money = f.format(c.money)
            listOfNotNull(
                stringResource(when {
                    c.account == null -> if (c.lent) (if (done) R.string.made_owes_you else R.string.make_owes_you) else if (done) R.string.made_you_owe else R.string.make_you_owe
                    done -> if (c.lent) R.string.made_lent else R.string.made_borrowed
                    else -> if (c.lent) R.string.make_lent else R.string.make_borrowed
                }, money, c.person) +
                    c.note?.let { " ($it)" }.orEmpty() + if (done) "." else "?",
                c.due?.let { stringResource(R.string.make_due, dateLabel(it)) },
                if (done) null else if (c.account == null) stringResource(R.string.make_debt) else stringResource(if (c.lent) R.string.make_from_account else R.string.make_to_account, c.account.name),
            ).joinToString(" ")
        }
        is NewThing.PaidBack -> {
            val owed = c.open.net > 0
            stringResource(if (done) (if (owed) R.string.made_paid_you else R.string.made_paid_them) else if (owed) R.string.make_paid_you else R.string.make_paid_them, c.open.name, f.format(c.money), c.account.name)
        }
        is NewThing.Repeat -> {
            val often = stringResource(
                when (c.rule.frequency) {
                    Frequency.DAILY -> R.string.freq_day
                    Frequency.WEEKLY -> R.string.freq_week
                    Frequency.MONTHLY -> R.string.freq_month
                    Frequency.YEARLY -> R.string.freq_year
                },
            )
            val what = "${c.rule.merchant}, ${f.format(Money(c.rule.amountMinor, CurrencyCode(c.rule.currency)))} $often"
            val first = dateLabel(DayKey.toDate(c.rule.startDate))
            if (done) stringResource(R.string.made_repeat, what, first)
            else stringResource(if (c.rule.mode == RecurringMode.REMIND) R.string.make_repeat_remind else R.string.make_repeat, what, first, label(c.category), c.account.name)
        }
        is NewThing.Habit -> stringResource(
            if (done) R.string.made_habit else if (c.habit.evaluation == HabitEvaluation.MANUAL) R.string.make_habit_manual else R.string.make_habit_auto, c.habit.name,
        )
        is NewThing.Categories -> {
            val what = c.items.joinToString(", ") { "${it.icon} ${it.name}" }
            if (done) stringResource(R.string.made_category, what)
            else if (c.under != null) stringResource(R.string.make_category_under, what, label(c.under)) else stringResource(R.string.make_category, what)
        }
        is NewThing.Project -> {
            val p = c.project
            val what = "${p.icon} ${p.name}" + p.budgetMinor?.let { " (" + f.format(Money(it, CurrencyCode(p.budgetCurrency!!))) + ")" }.orEmpty()
            stringResource(if (done) R.string.made_project else R.string.make_project, what)
        }
        is NewThing.Account -> {
            val a = c.account
            val what = "${a.icon} ${a.name}"
            if (done) stringResource(R.string.made_account, what)
            else if (a.openingBalanceMinor != 0L) stringResource(R.string.make_account_with, what, f.format(Money(a.openingBalanceMinor, CurrencyCode(a.currency))))
            else stringResource(R.string.make_account, what)
        }
        is NewThing.Goal -> {
            val g = c.goal
            val what = "${g.icon} ${g.name}, " + f.format(Money(g.targetMinor, CurrencyCode(g.currency)))
            val by = g.deadline?.let { " " + stringResource(R.string.make_goal_by, dateLabel(DayKey.toDate(it))) }.orEmpty()
            stringResource(if (done) R.string.made_goal else R.string.make_goal, what + by)
        }
        is NewThing.GoalMoney -> {
            val g = "${c.goal.icon} ${c.goal.name}"
            val now = stringResource(R.string.goal_of, f.format(c.savedAfter), f.format(Money(c.goal.targetMinor, CurrencyCode(c.goal.currency))))
            stringResource(
                if (c.out) (if (done) R.string.made_goal_take else R.string.make_goal_take) else if (done) R.string.made_goal_add else R.string.make_goal_add,
                f.format(c.money), g, now,
            )
        }
        is NewThing.RemoveLoans -> stringResource(if (done) R.string.made_remove_loans else R.string.make_remove_loans, c.person)
        is NewThing.RemoveHabit -> stringResource(if (done) R.string.made_remove_habit else R.string.make_remove_habit, c.habit.name)
        is NewThing.RemoveBudget -> {
            val what = (c.category?.let { label(it) } ?: stringResource(R.string.chat_budget_overall)) +
                if (c.budget.period == com.androidwalesir.accuratemoneytracker.data.db.entity.BudgetPeriod.WEEKLY) " (" + stringResource(R.string.freq_week) + ")" else ""
            stringResource(if (done) R.string.made_remove_budget else R.string.make_remove_budget, what, f.format(c.money))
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
    SmallTalk.Period.ThisYear -> stringResource(R.string.chat_period_year)
    is SmallTalk.Period.LastDays -> pluralStringResource(R.plurals.chat_period_days, p.days, p.days)
    is SmallTalk.Period.Month -> stringResource(R.string.chat_period_named, java.time.Month.of(p.month).getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, LocalFormatting.current.locale))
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
