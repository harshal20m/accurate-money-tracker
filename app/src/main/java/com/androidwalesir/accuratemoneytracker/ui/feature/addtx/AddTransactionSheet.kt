package com.androidwalesir.accuratemoneytracker.ui.feature.addtx

import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.androidwalesir.accuratemoneytracker.core.locale.localizedDate
import com.androidwalesir.accuratemoneytracker.data.repo.LoanLink
import com.androidwalesir.accuratemoneytracker.ui.components.DatePickDialog
import com.androidwalesir.accuratemoneytracker.ui.components.LocalToday
import com.androidwalesir.accuratemoneytracker.ui.theme.sheetColor
import com.androidwalesir.accuratemoneytracker.ui.components.splitLabel
import com.androidwalesir.accuratemoneytracker.ui.components.SplitSheet
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Surface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.KeypadExpression
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.domain.BuildResult
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.OptionDialog
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import java.time.LocalDate
import java.time.format.FormatStyle

/**
 * Fast entry: type the amount on the keypad, tap a category, tap Save.
 * The account defaults to the last used one and the date to the selected calendar day.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddTransactionSheet(vm: AddTxViewModel, onFavourites: (FavouriteForm?) -> Unit = {}) {
    val form by vm.form.collectAsStateWithLifecycle()
    if (!form.visible) return
    val refs by vm.refs.collectAsStateWithLifecycle()
    val favourites by vm.favourites.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val separator = LocalFormatting.current.money.decimalSeparator
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }

    val currency = vm.currencyOf(form.accountId)
    val toCurrency = vm.currencyOf(form.toAccountId)
    val transfer = form.type == TransactionType.TRANSFER
    val otherCurrency = transfer && toCurrency != null && currency != null && toCurrency != currency

    // Save stays in sight on small phones and with large text, and so does the keypad while there's no text to type.
    // A phone held sideways has no room for that: there everything scrolls.
    val density = LocalDensity.current
    val windowHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    val tall = windowHeight >= 560.dp
    val keypadStays = tall && !form.showMore && !otherCurrency
    // Little room: a flatter grip and lower keys, so that the chips down to "More" fit above the keypad.
    val tight = windowHeight / density.fontScale < 700.dp

    ModalBottomSheet(
        containerColor = sheetColor(), onDismissRequest = vm::close, sheetState = sheetState, modifier = Modifier.testTag("add_sheet"),
        dragHandle = { Box(if (tight) Modifier.height(24.dp).wrapContentHeight(unbounded = true) else Modifier) { BottomSheetDefaults.DragHandle() } },
    ) {
        if (!form.ready) {
            Box(Modifier.height(200.dp)); return@ModalBottomSheet
        }
        val problems: @Composable () -> Unit = {
            val read = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            if (form.splitError) Text(stringResource(R.string.split_error), read, color = MaterialTheme.colorScheme.error)
            form.error?.let { Text(stringResource(it.messageRes()), read, color = MaterialTheme.colorScheme.error) }
        }
        val keypad: @Composable () -> Unit = {
            Keypad(minorUnits = currency?.minorUnits ?: 2, decimalSeparator = separator, onKey = vm::key, onClear = vm::clearAmount, keyHeight = if (tight) 48.dp else 52.dp)
        }
        val save: @Composable () -> Unit = {
            val label = refs.categories.firstOrNull { it.id == form.categoryId }?.let { categoryName(it) }
            Button(
                onClick = {
                    // Names of built-in categories are string resources, so the sheet supplies them.
                    vm.update { it.copy(splitLabel = label) }
                    vm.save(separator)
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("save_tx"),
            ) { Text(stringResource(R.string.action_save)) }
        }
        val scroll = rememberScrollState()
        Column(Modifier.semantics { testTagsAsResourceId = true }.fillMaxWidth().imePadding().navigationBarsPadding()) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val loan = form.loan
                    if (loan != null) LoanHeader(form.type, loan, Modifier.weight(1f))
                    else SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                        TransactionType.entries.forEachIndexed { i, t ->
                            SegmentedButton(
                                selected = form.type == t,
                                onClick = { vm.setType(t) },
                                shape = SegmentedButtonDefaults.itemShape(i, TransactionType.entries.size),
                            ) { Text(stringResource(t.labelRes()), maxLines = 1) }
                        }
                    }
                    if (form.id != 0L) {
                        IconButton(onClick = vm::delete) { Icon(Icons.Filled.Delete, stringResource(R.string.action_delete)) }
                    }
                }

                if (form.restored) Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth().testTag("draft_restored")) {
                    Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("📝 " + stringResource(R.string.tx_draft_restored), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = vm::startOver, modifier = Modifier.testTag("draft_clear")) { Text(stringResource(R.string.tx_draft_clear)) }
                    }
                }

                // Until something is typed: after that a tap would throw it away.
                AnimatedVisibility(form.plainNew && !transfer && AddDraft.of(form) == null && form.favourite == null && favourites.any { it.type == form.type }) {
                    FavouriteStrip(favourites.filter { it.type == form.type }, refs.categories, vm::useFavourite) { onFavourites(null) }
                }
                form.favourite?.let { fav ->
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth().testTag("fav_filled")) {
                        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            val name = favouriteName(fav, refs.categories)
                            Text(if (fav.amountMinor == null) stringResource(R.string.fav_type_amount, name) else "⭐ $name", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = vm::startOver, modifier = Modifier.testTag("fav_clear")) { Text(stringResource(R.string.tx_draft_clear)) }
                        }
                    }
                }

                AmountDisplay(form.expr, currency)

                if (!transfer) {
                    if (form.loan == null) CategoryGrid(refs.categories.filterNot { it.isArchived }, form.categoryId, refs.showSwipeHint, vm::swipeSeen, vm::setCategory)
                    PaymentModes(refs.paymentModes, form.paymentMode) { m -> vm.update { it.copy(paymentMode = m) } }
                }

                if (form.splitWith.isNotEmpty()) Text(
                    "👥 " + stringResource(R.string.split_edit_note, form.splitWith.joinToString(", ")), Modifier.testTag("split_note"),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // The whole bill, once an amount is typed.
                val whole = currency?.let { c -> KeypadExpression.evaluate(form.expr, c) }?.takeIf { it.minor > 0 }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val from = refs.accounts.firstOrNull { it.id == form.accountId }
                    val fromLabel = from?.let { "${it.icon} ${it.name}" } ?: stringResource(R.string.tx_choose_account)
                    AssistChip(
                        onClick = { dialog = "from" },
                        label = { Text(if (transfer) stringResource(R.string.tx_from, fromLabel) else fromLabel) },
                        modifier = Modifier.testTag("chip_account"),
                    )
                    if (transfer) {
                        val to = refs.accounts.firstOrNull { it.id == form.toAccountId }
                        AssistChip(
                            onClick = { dialog = "to" },
                            label = { Text(to?.let { stringResource(R.string.tx_to, "${it.icon} ${it.name}") } ?: stringResource(R.string.tx_choose_to_account)) },
                            modifier = Modifier.testTag("chip_to_account"),
                        )
                    }
                    AssistChip(onClick = { dialog = "date" }, label = { Text(dateLabel(form.date)) })
                    val project = refs.projects.firstOrNull { it.id == form.projectId }
                    if (!transfer && form.projectId != null) {
                        InputChip(
                            selected = true,
                            onClick = { dialog = "project" },
                            label = { Text(project?.let { "${it.icon} ${it.name}" } ?: stringResource(R.string.project_title)) },
                            trailingIcon = {
                                Icon(
                                    Icons.Filled.Close, stringResource(R.string.project_remove_from),
                                    Modifier.size(InputChipDefaults.IconSize).clickable { vm.update { it.copy(projectId = null) } },
                                )
                            },
                            modifier = Modifier.testTag("chip_project"),
                        )
                    }
                    if (form.id == 0L && form.type == TransactionType.EXPENSE) FilterChip(
                        selected = form.split != null,
                        onClick = { dialog = "split" },
                        enabled = whole != null,
                        label = { Text(splitLabel(whole, form.split), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("chip_split"),
                    )
                    AssistChip(
                        onClick = { vm.update { it.copy(showMore = !it.showMore) } },
                        label = { Text(stringResource(R.string.tx_more)) },
                        trailingIcon = { Icon(if (form.showMore) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null) },
                    )
                    // The way in before there are any, and from an entry that is made again and again.
                    val old = form.original
                    if (!transfer && (form.plainNew && favourites.isEmpty() || old != null && old.lendBorrowId == null && old.categoryId != null)) AssistChip(
                        onClick = { onFavourites(old?.let(FavouriteForm::from)) },
                        label = { Text("⭐ " + stringResource(if (old == null) R.string.fav_title else R.string.fav_make)) },
                        modifier = Modifier.testTag("chip_favourite"),
                    )
                }

                if (otherCurrency && toCurrency != null) {
                    OutlinedTextField(
                        value = form.toAmountText,
                        onValueChange = { v -> vm.update { it.copy(toAmountText = v) } },
                        label = { Text(stringResource(R.string.tx_amount_received, toCurrency.code)) },
                        supportingText = { Text(stringResource(R.string.tx_amount_received_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                AnimatedVisibility(form.showMore) {
                    MoreFields(vm, form, refs, currency, transfer, onPickProject = { dialog = "project" })
                }

                if (!tall) problems()
                if (!keypadStays) keypad()
                if (!tall) { save(); Box(Modifier.height(8.dp)) }
            }
            if (tall) {
                if (scroll.canScrollForward) HorizontalDivider()
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    problems()
                    if (keypadStays) keypad()
                    save()
                }
            }
        }
    }

    val bill = currency?.let { c -> KeypadExpression.evaluate(form.expr, c) }?.takeIf { it.minor > 0 }
    when (dialog) {
        "split" -> if (bill != null) {
            val people by vm.people.collectAsStateWithLifecycle()
            SplitSheet(bill, form.split, people, onDone = { vm.setSplit(it); dialog = null }, onDismiss = { dialog = null })
        }
        "from", "to" -> {
            val isFrom = dialog == "from"
            OptionDialog(
                stringResource(R.string.tx_choose_account),
                // A loan is counted in one currency.
                refs.accounts.filter { form.loan == null || it.currency == form.original?.currency },
                refs.accounts.firstOrNull { it.id == if (isFrom) form.accountId else form.toAccountId },
                { a: AccountEntity -> "${a.icon} ${a.name} · ${a.currency}" },
                { a -> vm.update { if (isFrom) it.copy(accountId = a.id) else it.copy(toAccountId = a.id) } },
                { dialog = null },
            )
        }
        "project" -> {
            val options: List<com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectEntity?> =
                listOf(null) + refs.projects.filter { it.status == com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectStatus.ACTIVE || it.id == form.projectId }
            val none = stringResource(R.string.project_none)
            OptionDialog(
                stringResource(R.string.project_title),
                options,
                refs.projects.firstOrNull { it.id == form.projectId },
                { p -> p?.let { "${it.icon} ${it.name}" } ?: none },
                { p -> vm.update { it.copy(projectId = p?.id) } },
                { dialog = null },
            )
        }
        "date" -> DatePickDialog(form.date, onPick = { d -> vm.update { it.copy(date = d, time = if (d == it.date) it.time else null) } }, onDismiss = { dialog = null })
    }
}

@Composable
fun dateLabel(date: LocalDate): String {
    val today = LocalToday.current
    return when (date) {
        today -> stringResource(R.string.date_today)
        today.minusDays(1) -> stringResource(R.string.date_yesterday)
        else -> localizedDate(FormatStyle.MEDIUM, LocalFormatting.current.locale).format(date)
    }
}

/** A loan's entry can't become an ordinary one: where the types are otherwise, it says what it is. */
@Composable
private fun LoanHeader(type: TransactionType, loan: LoanLink, modifier: Modifier) {
    val out = type == TransactionType.EXPENSE
    val title = if (loan.opens) { if (out) R.string.loan_lent_to else R.string.loan_borrowed_from } else if (out) R.string.loan_back_to else R.string.loan_back_from
    Column(modifier.testTag("loan_entry")) {
        Text("🤝 " + stringResource(title, loan.person), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.loan_edit_note) + if (loan.opens) " " + stringResource(R.string.loan_edit_follows) else "",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AmountDisplay(expr: String, currency: CurrencyCode?) {
    val f = LocalFormatting.current.exact
    val value = currency?.let { KeypadExpression.evaluate(expr, it) }
    val main = when {
        currency == null -> expr
        value != null -> f.format(value)
        expr.isEmpty() -> f.format(Money.zero(currency))
        else -> expr
    }
    val spoken = value?.let { f.formatSpoken(it) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        if (KeypadExpression.hasOperator(expr)) {
            Text(expr, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            main,
            style = MaterialTheme.typography.displaySmall,
            textAlign = TextAlign.End,
            modifier = Modifier.testTag("amount_display").semantics {
                liveRegion = LiveRegionMode.Polite
                if (spoken != null) contentDescription = spoken
            },
        )
    }
}

@Composable
private fun CategoryGrid(categories: List<CategoryEntity>, selected: Long?, hint: Boolean, onSwiped: () -> Unit, onSelect: (Long) -> Unit) {
    val state = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    if (hint) LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex > 0 }.first { it }
        onSwiped()
    }
    // A category from last time may sit further along: bring it into view once.
    LaunchedEffect(categories.isNotEmpty()) {
        val i = categories.indexOfFirst { it.id == selected }
        if (i >= 4 && !hint) state.scrollToItem(i)
    }
    LazyHorizontalGrid(
        state = state,
        rows = GridCells.Fixed(2),
        modifier = Modifier.fillMaxWidth().height(112.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(categories, key = { it.id }) { c ->
            FilterChip(
                selected = c.id == selected,
                onClick = { onSelect(c.id) },
                label = { Text("${c.icon} ${categoryName(c)}", maxLines = 1) },
                modifier = Modifier.testTag("category_chip"),
            )
        }
    }
    if (hint && state.canScrollForward) SwipeHint { scope.launch { state.animateScrollToItem(state.firstVisibleItemIndex + 4) } }
}

/** For new users: says the chips scroll sideways, with an arrow that nudges a few times. Tapping it scrolls. */
@Composable
private fun SwipeHint(onClick: () -> Unit) {
    val shift = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        repeat(4) {
            shift.animateTo(8f, tween(350))
            shift.animateTo(0f, tween(350))
            delay(500)
        }
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Surface(
            onClick = onClick, shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.testTag("swipe_hint"),
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.tx_swipe_hint), style = MaterialTheme.typography.labelMedium)
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
                    Modifier.padding(start = 4.dp).size(18.dp).graphicsLayer { translationX = shift.value * density },
                )
            }
        }
    }
}

@Composable
internal fun PaymentModes(modes: List<String>, selected: String?, onSelect: (String?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.tx_paid_with), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        modes.forEach { m ->
            FilterChip(
                selected = selected == m,
                onClick = { onSelect(if (selected == m) null else m) },
                label = { Text(paymentModeLabel(m)) },
                modifier = Modifier.testTag("pay_$m"),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoreFields(vm: AddTxViewModel, form: AddTxForm, refs: AddTxRefs, currency: CurrencyCode?, transfer: Boolean, onPickProject: () -> Unit) {
    val res = LocalResources.current
    var quick by rememberSaveable { mutableStateOf("") }
    fun applyQuick() {
        vm.applyQuick(quick, refs.categories.associate { it.id to categoryName(it, res) }); quick = ""
    }
    val base = refs.baseCurrency
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!transfer) {
            if (form.loan == null) OutlinedTextField(
                value = quick,
                onValueChange = { quick = it },
                label = { Text(stringResource(R.string.tx_quick_entry)) },
                placeholder = { Text(stringResource(R.string.tx_quick_entry_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { applyQuick() }),
                trailingIcon = { TextButton(onClick = ::applyQuick, enabled = quick.isNotBlank()) { Text(stringResource(R.string.action_apply)) } },
                modifier = Modifier.fillMaxWidth(),
            )
            if (form.aiWorking) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
            if (form.aiFilled) Text(
                "✨ " + stringResource(R.string.ai_filled),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = form.merchant,
                onValueChange = vm::setMerchant,
                label = { Text(stringResource(R.string.tx_merchant)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        OutlinedTextField(
            value = form.note,
            onValueChange = { v -> vm.update { it.copy(note = v) } },
            label = { Text(stringResource(R.string.tx_note)) },
            modifier = Modifier.fillMaxWidth(),
        )
        if (!transfer && form.original?.lendBorrowId == null && refs.projects.any { it.status == com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectStatus.ACTIVE } && form.projectId == null) {
            AssistChip(
                onClick = onPickProject,
                label = { Text(stringResource(R.string.project_add_to)) },
                modifier = Modifier.testTag("pick_project"),
            )
        }
        OutlinedTextField(
            value = form.tagsText,
            onValueChange = { v -> vm.update { it.copy(tagsText = v) } },
            label = { Text(stringResource(R.string.tx_tags)) },
            supportingText = { Text(stringResource(R.string.tx_tags_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!transfer && currency != null && base != null && currency != base) {
            OutlinedTextField(
                value = form.rateText,
                onValueChange = { v -> vm.update { it.copy(rateText = v) } },
                label = { Text(stringResource(R.string.tx_rate_to_base, currency.code, base.code)) },
                supportingText = {
                    val suggested = refs.fx?.rate(currency, base)
                    if (suggested != null && form.rateText.isBlank()) {
                        Text(stringResource(R.string.tx_rate_auto, suggested.setScale(4, java.math.RoundingMode.HALF_EVEN).stripTrailingZeros().toPlainString()))
                    } else Text(stringResource(R.string.tx_rate_hint))
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun paymentModeLabel(key: String): String = stringResource(
    when (key) {
        "UPI" -> R.string.pm_upi
        "PIX" -> R.string.pm_pix
        "IDEAL" -> R.string.pm_ideal
        "MOBILE_MONEY" -> R.string.pm_mobile_money
        "ALIPAY_WECHAT" -> R.string.pm_alipay_wechat
        "CASH" -> R.string.pm_cash
        "CARD" -> R.string.pm_card
        "BANK_TRANSFER" -> R.string.pm_bank_transfer
        "WALLET" -> R.string.pm_wallet
        else -> R.string.pm_other
    }
)

fun TransactionType.labelRes() = when (this) {
    TransactionType.EXPENSE -> R.string.type_expense
    TransactionType.INCOME -> R.string.type_income
    TransactionType.TRANSFER -> R.string.type_transfer
}

private fun BuildResult.Error.messageRes() = when (this) {
    BuildResult.Error.AMOUNT_REQUIRED -> R.string.tx_error_amount
    BuildResult.Error.ACCOUNT_REQUIRED -> R.string.tx_error_account
    BuildResult.Error.SAME_ACCOUNT -> R.string.tx_error_same_account
    BuildResult.Error.TO_AMOUNT_REQUIRED -> R.string.tx_error_to_amount
    BuildResult.Error.CATEGORY_REQUIRED -> R.string.tx_error_category
}
