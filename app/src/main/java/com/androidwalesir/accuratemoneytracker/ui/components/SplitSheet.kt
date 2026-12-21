package com.androidwalesir.accuratemoneytracker.ui.components

import com.androidwalesir.accuratemoneytracker.ui.theme.sheetColor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.AmountParser
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.domain.Split
import com.androidwalesir.accuratemoneytracker.domain.SplitMath
import com.androidwalesir.accuratemoneytracker.domain.SplitPerson
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting

/** Who shares [total], who paid it, and each one's part. [known]: people the user already has loans with. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SplitSheet(total: Money, initial: Split?, known: List<String>, onDone: (Split?) -> Unit, onDismiss: () -> Unit) {
    val f = LocalFormatting.current.exact
    val sep = f.decimalSeparator
    var names by rememberSaveable { mutableStateOf(initial?.people?.map { it.name }.orEmpty()) }
    // What the user typed as someone's share, by name; the others get equal parts of the rest.
    var typed by rememberSaveable {
        mutableStateOf(initial?.people?.mapNotNull { p -> p.fixedMinor?.let { p.name to Money(it, total.currency).toMajor().stripTrailingZeros().toPlainString().replace('.', sep) } }.orEmpty().toMap())
    }
    var paidBy by rememberSaveable { mutableStateOf(initial?.paidBy) }
    var adding by rememberSaveable { mutableStateOf("") }

    fun amount(text: String): Long? = (AmountParser.parse(text, total.currency, sep) as? AmountParser.Result.Ok)?.money?.minor
    fun add(raw: String) {
        val n = raw.trim().replace(Regex("\\s+"), " ").take(40)
        if (n.isNotEmpty() && names.none { it.equals(n, true) }) names = names + (known.firstOrNull { it.equals(n, true) } ?: n)
        adding = ""
    }
    // A name still in the field counts too, so nobody is lost by tapping Done first.
    val all = names + listOfNotNull(adding.trim().ifEmpty { null }?.takeIf { n -> names.none { it.equals(n, true) } })
    fun current(of: List<String>) = Split(of.map { n -> SplitPerson(n, typed[n]?.ifBlank { null }?.let { amount(it) ?: 0L }) }, paidBy?.takeIf { it in of })
    val split = current(names)
    val shares = SplitMath.shares(total.minor, split)

    ModalBottomSheet(containerColor = sheetColor(), onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.semantics { testTagsAsResourceId = true }.testTag("split_sheet").imePadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("👥 " + stringResource(R.string.split_title, f.format(total)), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                adding, { adding = it }, Modifier.fillMaxWidth().testTag("split_name"),
                label = { Text(stringResource(R.string.split_add)) }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add(adding) }),
                trailingIcon = { IconButton(onClick = { add(adding) }, enabled = adding.isNotBlank(), modifier = Modifier.testTag("split_add")) { Icon(Icons.Filled.Add, stringResource(R.string.split_add)) } },
            )
            val ideas = known.filter { k -> names.none { it.equals(k, true) } && (adding.isBlank() || k.contains(adding.trim(), true)) }.take(8)
            if (ideas.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ideas.forEach { k -> SuggestionChip(onClick = { add(k) }, label = { Text("＋ $k") }, modifier = Modifier.testTag("split_known")) }
            }

            if (names.isNotEmpty()) {
                Text(stringResource(R.string.split_who_paid), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(split.paidBy == null, { paidBy = null }, { Text(stringResource(R.string.split_me)) }, Modifier.testTag("split_payer_me"))
                    names.forEach { n -> FilterChip(split.paidBy == n, { paidBy = n }, { Text(n) }, Modifier.testTag("split_payer")) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.split_shares), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    if (typed.values.any { it.isNotBlank() }) TextButton(onClick = { typed = emptyMap() }, modifier = Modifier.testTag("split_equal")) { Text(stringResource(R.string.split_equally)) }
                }
                Row(Modifier.padding(end = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.split_you), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Text(shares?.let { f.format(Money(it.mine, total.currency)) } ?: "–", Modifier.testTag("split_mine"), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                }
                names.forEachIndexed { i, n ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(n, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                        OutlinedTextField(
                            typed[n].orEmpty(), { v -> typed = typed + (n to v.filter { it.isDigit() || it == sep || it == '.' || it == ',' }) },
                            Modifier.width(150.dp).testTag("split_share"), singleLine = true, isError = shares == null && !typed[n].isNullOrBlank(),
                            placeholder = { shares?.let { Text(f.format(Money(it.others[i], total.currency)), maxLines = 1) } },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        )
                        IconButton(onClick = { names = names - n; typed = typed - n; if (paidBy == n) paidBy = null }) { Icon(Icons.Filled.Close, stringResource(R.string.split_remove, n)) }
                    }
                }
                Surface(shape = MaterialTheme.shapes.large, color = if (shares == null) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        splitText(total, split) ?: stringResource(R.string.split_error), Modifier.padding(16.dp).testTag("split_result"), style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else Text(stringResource(R.string.split_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            val ready = SplitMath.shares(total.minor, current(all)) != null
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (initial != null) TextButton(onClick = { onDone(null) }, modifier = Modifier.testTag("split_none")) { Text(stringResource(R.string.split_none)) }
                Button(onClick = { onDone(current(all)) }, enabled = ready, modifier = Modifier.weight(1f).testTag("split_done")) { Text(stringResource(R.string.action_done)) }
            }
        }
    }
}

/** "Raj owes you ₹400, Amit owes you ₹400." or "You owe Raj ₹400."; null when the shares don't work out. */
@Composable
fun splitText(total: Money, split: Split): String? {
    val f = LocalFormatting.current.exact
    val debts = SplitMath.debts(total.minor, split) ?: return null
    return debts.map { (n, m) -> stringResource(if (split.paidBy == null) R.string.split_owes_you else R.string.split_you_owe, n, f.format(Money(m, total.currency))) }.joinToString("\n")
}

/** The chip's label: "👥 Raj, Amit · you ₹400". */
@Composable
fun splitLabel(total: Money?, split: Split?): String {
    if (split == null) return "👥 " + stringResource(R.string.split_chip)
    val names = split.people.joinToString(", ") { it.name }
    val mine = total?.let { SplitMath.shares(it.minor, split)?.mine } ?: return "👥 " + names.ifEmpty { stringResource(R.string.split_chip) }
    return "👥 $names · " + stringResource(R.string.split_your_share, LocalFormatting.current.exact.format(Money(mine, total.currency)))
}
