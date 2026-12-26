package com.androidwalesir.accuratemoneytracker.ui.feature.insights

import com.androidwalesir.accuratemoneytracker.core.locale.localizedDate
import com.androidwalesir.accuratemoneytracker.ui.navigation.LocalNavBarSpace
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import com.androidwalesir.accuratemoneytracker.ui.components.AppCard
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.domain.BucketSize
import com.androidwalesir.accuratemoneytracker.domain.CalendarMath
import com.androidwalesir.accuratemoneytracker.domain.ChartSlice
import com.androidwalesir.accuratemoneytracker.domain.ChartSlice.Part
import com.androidwalesir.accuratemoneytracker.domain.InsightsCalculator
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.MoneyText
import com.androidwalesir.accuratemoneytracker.ui.components.MoneyStatTile
import com.androidwalesir.accuratemoneytracker.ui.components.MultiOptionDialog
import com.androidwalesir.accuratemoneytracker.ui.components.OptionDialog
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.paymentModeLabel
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import com.androidwalesir.accuratemoneytracker.ui.theme.expenseColor
import com.androidwalesir.accuratemoneytracker.ui.theme.incomeColor
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.FormatStyle
import java.time.format.TextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartsTab(s: InsightsUi, onFilter: ((ChartFilter) -> ChartFilter) -> Unit, onOpen: (ChartSlice, Boolean) -> Unit = { _, _ -> }) {
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val currency = s.currency
    val open: (Part) -> Unit = { p -> s.range?.let { onOpen(ChartSlice(it, p), false) } }
    LazyColumn(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        item { FilterBar(s) { dialog = it } }
        if (currency == null || s.loading) return@LazyColumn
        val r = s.result
        item { Section { SummaryCard(s, currency) { t -> s.range?.let { onOpen(ChartSlice(it, Part.All, t), false) } } } }
        if (r.expenseMinor == 0L && r.incomeMinor == 0L) {
            item {
                Text(
                    stringResource(R.string.insights_no_data),
                    modifier = Modifier.padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            item { Section { CategoryCard(s, currency, open) } }
            item { Section { BucketsCard(s, currency) { onOpen(it, false) } } }
        }
        item { Section { TrendCard(s, currency) { onOpen(it, true) } } }
        if (r.expenseMinor > 0) {
            item { Section { RankCard(stringResource(R.string.insights_by_account), r.byAccount.map { (id, v) -> (s.accounts[id]?.let { "${it.icon} ${it.name}" } ?: "?") to v }, r.expenseMinor, currency) { open(Part.Account(r.byAccount[it].first)) } } }
            item {
                Section {
                    RankCard(
                        stringResource(R.string.insights_by_payment_mode),
                        r.byPaymentMode.map { (k, v) -> (k?.let { paymentModeLabel(it) } ?: stringResource(R.string.insights_not_set)) to v },
                        r.expenseMinor, currency,
                    ) { open(Part.PaidWith(r.byPaymentMode[it].first)) }
                }
            }
            if (r.topMerchants.isNotEmpty()) item { Section { RankCard(stringResource(R.string.insights_top_merchants), r.topMerchants, r.expenseMinor, currency) { open(Part.Shop(r.topMerchants[it].first)) } } }
            item { Section { WeekdayCard(s, currency, open) } }
        }
        item { Spacer(Modifier.height(24.dp + LocalNavBarSpace.current)) }
    }

    when (dialog) {
        "range" -> OptionDialog(
            stringResource(R.string.insights_range),
            RangePreset.entries,
            s.filter.preset,
            { p: RangePreset -> stringResource(p.labelRes()) },
            { p -> if (p == RangePreset.CUSTOM) dialog = "custom" else onFilter { it.copy(preset = p) } },
            { if (dialog == "range") dialog = null },
        )
        "custom" -> {
            val state = rememberDateRangePickerState()
            fun day(ms: Long?) = ms?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
            DatePickerDialog(
                onDismissRequest = { dialog = null },
                confirmButton = {
                    TextButton(onClick = {
                        val a = day(state.selectedStartDateMillis)
                        if (a != null) onFilter { it.copy(preset = RangePreset.CUSTOM, custom = DateRange(a, day(state.selectedEndDateMillis) ?: a)) }
                        dialog = null
                    }) { Text(stringResource(R.string.action_apply)) }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } },
            ) { DateRangePicker(state, modifier = Modifier.weight(1f)) }
        }
        "account" -> {
            val list = s.accounts.values.sortedBy { it.sortOrder }
            MultiOptionDialog(
                stringResource(R.string.search_accounts), list, list.filter { it.id in s.filter.accountIds }.toSet(),
                { a: AccountEntity -> "${a.icon} ${a.name}" },
                { sel -> onFilter { it.copy(accountIds = sel.map(AccountEntity::id).toSet()) } },
                { dialog = null },
            )
        }
        "category" -> {
            val all = s.categories.values.filter { !it.isArchived }
            val tree = all.filter { it.parentId == null }.sortedWith(compareBy({ it.type }, { it.sortOrder })).flatMap { p -> listOf(p) + all.filter { it.parentId == p.id } }
            MultiOptionDialog(
                stringResource(R.string.search_categories), tree, tree.filter { it.id in s.filter.categoryIds }.toSet(),
                { c: CategoryEntity -> (if (c.parentId != null) "    " else "") + "${c.icon} ${categoryName(c)}" },
                { sel -> onFilter { it.copy(categoryIds = sel.map(CategoryEntity::id).toSet()) } },
                { dialog = null },
            )
        }
        "tag" -> {
            val options = listOf("") + s.tags.map { it.name }
            OptionDialog(
                stringResource(R.string.insights_tag), options, s.filter.tag,
                { t: String -> if (t.isEmpty()) stringResource(R.string.insights_any) else "#$t" },
                { t -> onFilter { it.copy(tag = t) } },
                { dialog = null },
            )
        }
        "currency" -> {
            val options = listOf("") + s.currencies
            OptionDialog(
                stringResource(R.string.insights_currency), options, s.filter.currency.orEmpty(),
                { c: String -> if (c.isEmpty()) stringResource(R.string.insights_all_currencies) else c },
                { c -> onFilter { it.copy(currency = c.ifEmpty { null }) } },
                { dialog = null },
            )
        }
    }
}

@Composable
private fun Section(content: @Composable () -> Unit) {
    AppCard(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun CardTitle(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })

@Composable
private fun FilterBar(s: InsightsUi, open: (String) -> Unit) {
    val f = s.filter
    val locale = LocalFormatting.current.locale
    val df = localizedDate(FormatStyle.MEDIUM, locale)
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = true,
            onClick = { open("range") },
            label = {
                Text(
                    if (f.preset == RangePreset.CUSTOM && s.range != null) df.format(s.range.start) + " – " + df.format(s.range.endInclusive)
                    else stringResource(f.preset.labelRes())
                )
            },
        )
        FilterChip(f.accountIds.isNotEmpty(), { open("account") }, { Text(withCount(R.string.search_accounts, f.accountIds.size)) })
        FilterChip(f.categoryIds.isNotEmpty(), { open("category") }, { Text(withCount(R.string.search_categories, f.categoryIds.size)) })
        if (s.tags.isNotEmpty() || f.tag.isNotEmpty()) {
            FilterChip(f.tag.isNotEmpty(), { open("tag") }, { Text(if (f.tag.isEmpty()) stringResource(R.string.insights_tag) else "#${f.tag}") })
        }
        if (s.currencies.size > 1 || f.currency != null) {
            FilterChip(f.currency != null, { open("currency") }, { Text(f.currency ?: stringResource(R.string.insights_currency)) })
        }
    }
}

@Composable
private fun withCount(res: Int, n: Int) = stringResource(res) + if (n > 0) " ($n)" else ""

@Composable
private fun SummaryCard(s: InsightsUi, currency: CurrencyCode, onOpen: (TransactionType) -> Unit) {
    val r = s.result
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MoneyStatTile("💸", stringResource(R.string.cal_spent), Money(r.expenseMinor, currency), expenseColor(), Modifier.weight(1f).testTag("chart_spent"), if (r.expenseMinor > 0) ({ onOpen(TransactionType.EXPENSE) }) else null)
        MoneyStatTile("💰", stringResource(R.string.cal_income), Money(r.incomeMinor, currency), incomeColor(), Modifier.weight(1f).testTag("chart_income"), if (r.incomeMinor > 0) ({ onOpen(TransactionType.INCOME) }) else null)
        MoneyStatTile("⚖️", stringResource(R.string.cal_net), Money(r.netMinor, currency), Color.Unspecified, Modifier.weight(1f))
    }
    if (s.filter.currency != null) {
        Text(stringResource(R.string.insights_currency_note, currency.code), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else if (r.unconverted > 0) {
        Text(
            androidx.compose.ui.res.pluralStringResource(R.plurals.cal_unconverted_note_plural, r.unconverted, r.unconverted),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}


@Composable
private fun CategoryCard(s: InsightsUi, currency: CurrencyCode, onOpen: (Part) -> Unit) {
    val r = s.result
    if (r.byCategory.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val palette = chartPalette(scheme.primary, scheme.secondary, scheme.tertiary)
    // Top 6, the rest as "Other".
    val top = r.byCategory.take(6)
    val rest = r.byCategory.drop(6).sumOf { it.second }
    val other = stringResource(R.string.insights_other)
    val uncategorized = stringResource(R.string.tx_uncategorized)
    val items = top.mapIndexed { i, (id, v) ->
        val c = id?.let { s.categories[it] }
        Triple(c?.let { "${it.icon} ${categoryName(it)}" } ?: uncategorized, v, c?.color?.let { Color(it) } ?: palette[i % palette.size])
    } + if (rest > 0) listOf(Triple(other, rest, scheme.outline)) else emptyList()
    fun part(i: Int) = if (i < top.size) Part.Category(top[i].first) else Part.OtherThan(top.map { it.first }.toSet())
    CardTitle(stringResource(R.string.insights_by_category))
    Donut(items.map { it.second }, items.map { it.third }, Modifier.fillMaxWidth().padding(vertical = 8.dp), onTap = { onOpen(part(it)) }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.cal_spent), style = MaterialTheme.typography.labelMedium)
            Text(LocalFormatting.current.money.formatCompact(Money(r.expenseMinor, currency)), style = MaterialTheme.typography.titleMedium)
        }
    }
    items.forEachIndexed { i, (label, v, color) -> ShareRow(label, v, r.expenseMinor, currency, color, Modifier.testTag("chart_row")) { onOpen(part(i)) } }
}

@Composable
private fun BucketsCard(s: InsightsUi, currency: CurrencyCode, onOpen: (ChartSlice) -> Unit) {
    val r = s.result
    val locale = LocalFormatting.current.locale
    val f = LocalFormatting.current.money
    val daily = r.bucketSize == BucketSize.DAY
    CardTitle(stringResource(if (daily) R.string.insights_daily else R.string.insights_monthly))
    Text(stringResource(R.string.slice_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val labels = r.buckets.map {
        if (daily) it.start.dayOfMonth.toString() else it.start.month.getDisplayName(TextStyle.SHORT_STANDALONE, locale)
    }
    val peak = r.buckets.maxByOrNull { it.expenseMinor }
    val spoken = peak?.takeIf { it.expenseMinor > 0 }?.let {
        stringResource(R.string.insights_peak, localizedDate(FormatStyle.MEDIUM, locale).format(it.start), f.formatSpoken(Money(it.expenseMinor, currency)))
    } ?: ""
    MoneyColumnChart(listOf(r.buckets.map { it.expenseMinor }), listOf(expenseColor()), currency, { labels.getOrElse(it) { "" } }, spoken, Modifier.testTag("chart_bars")) { i ->
        val bucket = r.buckets.getOrNull(i)
        if (bucket != null && s.range != null) onOpen(ChartSlice.bar(s.range, r.bucketSize, bucket.start))
    }
}

@Composable
private fun TrendCard(s: InsightsUi, currency: CurrencyCode, onOpen: (ChartSlice) -> Unit) {
    if (s.trend.isEmpty()) return
    val locale = LocalFormatting.current.locale
    val f = LocalFormatting.current.money
    CardTitle(stringResource(R.string.insights_trend))
    val labels = s.trend.map { it.range.endInclusive.month.getDisplayName(TextStyle.SHORT_STANDALONE, locale) }
    val spoken = s.trend.joinToString("; ") { t ->
        t.range.endInclusive.month.getDisplayName(TextStyle.FULL_STANDALONE, locale) + ": " +
            f.formatSpoken(Money(t.expenseMinor, currency)) + " / " + f.formatSpoken(Money(t.incomeMinor, currency))
    }
    MoneyColumnChart(
        listOf(s.trend.map { it.expenseMinor }, s.trend.map { it.incomeMinor }),
        listOf(expenseColor(), incomeColor()),
        currency,
        { labels.getOrElse(it) { "" } },
        spoken,
        Modifier.testTag("chart_trend"),
    ) { i -> s.trend.getOrNull(i)?.let { onOpen(ChartSlice(it.range, Part.Bar(month = true))) } }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("■ " + stringResource(R.string.cal_spent), color = expenseColor(), style = MaterialTheme.typography.labelMedium)
        Text("■ " + stringResource(R.string.cal_income), color = incomeColor(), style = MaterialTheme.typography.labelMedium)
    }
    s.change?.let { c ->
        val percent = c.percent ?: return@let
        val text = when {
            c.soFar -> if (percent >= 0) R.string.insights_mom_days_up else R.string.insights_mom_days_down
            else -> if (percent >= 0) R.string.insights_mom_up else R.string.insights_mom_down
        }
        Text(stringResource(text, kotlin.math.abs(percent)), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun RankCard(title: String, items: List<Pair<String, Long>>, total: Long, currency: CurrencyCode, onOpen: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val palette = chartPalette(scheme.primary, scheme.secondary, scheme.tertiary)
    CardTitle(title)
    items.take(8).forEachIndexed { i, (label, v) -> ShareRow(label, v, total, currency, palette[i % palette.size], Modifier.testTag("chart_row")) { onOpen(i) } }
}

@Composable
private fun WeekdayCard(s: InsightsUi, currency: CurrencyCode, onOpen: (Part) -> Unit) {
    val locale = LocalFormatting.current.locale
    val days = CalendarMath.weekdays(s.firstDay)
    CardTitle(stringResource(R.string.insights_weekday))
    WeekdayHeat(
        labels = days.map { it.getDisplayName(TextStyle.NARROW_STANDALONE, locale) },
        values = days.map { s.result.byWeekday[it] ?: 0L },
        currency = currency,
        spokenDays = days.map { it.getDisplayName(TextStyle.FULL_STANDALONE, locale) },
        onTap = { onOpen(Part.Weekday(days[it])) },
    )
}

fun RangePreset.labelRes() = when (this) {
    RangePreset.THIS_MONTH -> R.string.range_this_month
    RangePreset.LAST_MONTH -> R.string.range_last_month
    RangePreset.LAST_3_MONTHS -> R.string.range_last_3_months
    RangePreset.THIS_YEAR -> R.string.range_this_year
    RangePreset.CUSTOM -> R.string.range_custom
}
