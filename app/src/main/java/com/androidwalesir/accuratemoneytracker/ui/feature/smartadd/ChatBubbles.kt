package com.androidwalesir.accuratemoneytracker.ui.feature.smartadd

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
    turn: ChatTurn, names: Map<Long, String>, last: Boolean, onFill: (String) -> Unit, onAsk: (String) -> Unit, modifier: Modifier = Modifier,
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
                    nudgeText(turn.nudge)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary) }
                }
            }
        }
        val distress = (turn.reply as? Reply.Said)?.kind == SmallTalk.Kind.DISTRESS
        if (last && !distress && turn.reply !is Reply.AskAmount) FlowRow(Modifier.fillMaxWidth().padding(start = 28.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        is Reply.Said -> stringArrayResource(r.kind.lines()).let { it[r.variant.mod(it.size)] }
        is Reply.Balances ->
            if (r.accounts == 0) stringResource(R.string.chat_no_accounts)
            else pluralStringResource(R.plurals.chat_balance, r.accounts, r.totals.joinToString(" + ") { f.format(it) }, r.accounts)
        is Reply.Total -> {
            val period = periodText(r.period)
            val category = r.category?.let { "${it.icon} ${names[it.id] ?: it.name}".trim() }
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
