package com.androidwalesir.accuratemoneytracker.ui.feature.accounts

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.AmountParser
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountWithBalance
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.domain.BuildResult
import com.androidwalesir.accuratemoneytracker.domain.CardBill
import com.androidwalesir.accuratemoneytracker.domain.TransactionBuilder
import com.androidwalesir.accuratemoneytracker.domain.TransactionInput
import com.androidwalesir.accuratemoneytracker.notification.Notifications
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.ChoiceCard
import com.androidwalesir.accuratemoneytracker.ui.components.ChoiceSheet
import com.androidwalesir.accuratemoneytracker.ui.components.DatePickDialog
import com.androidwalesir.accuratemoneytracker.ui.components.LocalToday
import com.androidwalesir.accuratemoneytracker.ui.components.ToastCenter
import com.androidwalesir.accuratemoneytracker.ui.components.ToastKind
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.dateLabel
import com.androidwalesir.accuratemoneytracker.ui.theme.expenseColor
import com.androidwalesir.accuratemoneytracker.ui.theme.incomeColor
import com.androidwalesir.accuratemoneytracker.ui.theme.sheetColor
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** "5 January". */
fun dayAndMonth(d: LocalDate, locale: Locale): String = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMMM"), locale).format(d)

/** The two sheets about one account, hosted once in the main screen: noting a card payment and correcting a balance. */
@HiltViewModel
class AccountSheetsViewModel @Inject constructor(
    private val saved: SavedStateHandle,
    private val accounts: AccountRepository,
    private val tx: TransactionRepository,
    private val categories: CategoryRepository,
    private val prefs: UserPrefsRepository,
    private val toasts: ToastCenter,
    private val clock: Clock,
    @param:ApplicationContext private val app: Context,
) : ViewModel() {
    data class Pay(val card: AccountWithBalance, val bill: CardBill?, val from: List<AccountWithBalance>, val usual: Long)

    private val payId = saved.getStateFlow(PAY, 0L)
    private val correctId = saved.getStateFlow(CORRECT, 0L)
    private val usual = saved.getStateFlow(USUAL, 0L)

    val pay = combine(payId, usual, accounts.observeWithBalances(), accounts.observeCardBills()) { id, u, all, bills ->
        val card = all.firstOrNull { it.account.id == id } ?: return@combine null
        val from = all.filter { it.account.id != id && it.account.type != AccountType.CREDIT_CARD && it.account.currency == card.account.currency }
        Pay(card, bills[id], from, (from.firstOrNull { it.account.id == u } ?: from.firstOrNull { it.account.type == AccountType.BANK } ?: from.firstOrNull())?.account?.id ?: 0)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val correct = combine(correctId, accounts.observeWithBalances(includeArchived = true)) { id, all -> all.firstOrNull { it.account.id == id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun openPay(card: Long) { viewModelScope.launch { saved[USUAL] = accounts.lastPaidFrom(card) ?: 0L; saved[PAY] = card } }
    fun openCorrect(account: Long) { saved[CORRECT] = account }
    fun close() { saved[PAY] = 0L; saved[CORRECT] = 0L }

    /** A transfer to the card: the purchases were the spending, this only settles them. */
    fun savePayment(card: AccountWithBalance, from: Long, minor: Long, date: LocalDate) {
        if (payId.value == 0L) return // a second tap
        close()
        viewModelScope.launch {
            val money = Money(minor, CurrencyCode(card.account.currency))
            val id = save(TransactionInput(type = TransactionType.TRANSFER, amount = money, accountId = from, toAccountId = card.account.id, date = date)) ?: return@launch
            NotificationManagerCompat.from(app).cancel(Notifications.cardId(card.account.id))
            toasts.show(ToastKind.SAVED, R.string.card_pay_saved, money, TransactionType.TRANSFER, detail = card.account.name, onUndo = { tx.delete(id) })
        }
    }

    /** Makes the account show [targetMinor]: through the balance it started with, or with an entry of today for the difference. */
    fun saveBalance(account: AccountWithBalance, targetMinor: Long, asEntry: Boolean, note: String) {
        val id = correctId.value
        if (id == 0L) return
        close()
        viewModelScope.launch {
            val now = accounts.observeWithBalances(includeArchived = true).map { l -> l.firstOrNull { it.account.id == id } }.first() ?: return@launch
            val diff = try { Math.subtractExact(targetMinor, now.balanceMinor) } catch (_: ArithmeticException) { return@launch }
            if (diff == 0L) return@launch
            val currency = CurrencyCode(account.account.currency)
            if (!asEntry) {
                accounts.shiftOpening(id, diff)
                toasts.show(ToastKind.SAVED, R.string.balance_done, Money(targetMinor, currency), detail = account.account.name, onUndo = { accounts.shiftOpening(id, -diff) })
                return@launch
            }
            val type = if (diff < 0) TransactionType.EXPENSE else TransactionType.INCOME
            val list = categories.observeAll().first().filter { it.type == if (diff < 0) CategoryType.EXPENSE else CategoryType.INCOME }
            val category = list.firstOrNull { it.nameResKey == if (diff < 0) "other_expense" else "other_income" } ?: list.firstOrNull() ?: return@launch
            val money = Money(Math.abs(diff), currency)
            val entry = save(TransactionInput(type = type, amount = money, accountId = id, categoryId = category.id, note = note, date = LocalDate.now(clock))) ?: return@launch
            toasts.show(ToastKind.SAVED, R.string.balance_done, money, type, category, onUndo = { tx.delete(entry) })
        }
    }

    private suspend fun save(input: TransactionInput): Long? {
        val base = prefs.prefs.first().baseCurrency ?: return null
        return (TransactionBuilder.build(input, base, clock.zone, ZonedDateTime.now(clock)) as? BuildResult.Ok)?.let { tx.save(it.entity) }
    }

    private companion object { const val PAY = "pay_card"; const val CORRECT = "correct_balance"; const val USUAL = "pay_from" }
}

@Composable
fun AccountSheets(vm: AccountSheetsViewModel) {
    val pay by vm.pay.collectAsStateWithLifecycle()
    val correct by vm.correct.collectAsStateWithLifecycle()
    pay?.let { PaySheet(it, vm::savePayment, vm::close) }
    correct?.let { CorrectSheet(it, vm::saveBalance, vm::close) }
}

/** The bill inside a card's row and on its page: what's left to pay and by when. */
@Composable
fun CardBillPanel(bill: CardBill, onPay: () -> Unit, modifier: Modifier = Modifier) {
    val f = LocalFormatting.current
    val currency = CurrencyCode(bill.account.currency)
    val days = bill.daysLeft(LocalToday.current)
    val scheme = MaterialTheme.colorScheme
    val date = dayAndMonth(bill.date, f.locale)
    if (bill.leftMinor == 0L) {
        Text("✓ " + stringResource(R.string.card_bill_paid, date), modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).testTag("card_bill"), style = MaterialTheme.typography.bodyMedium, color = scheme.primary)
        return
    }
    val late = days != null && days < 0
    Surface(modifier.fillMaxWidth().testTag("card_bill"), shape = RoundedCornerShape(20.dp), color = if (late) scheme.errorContainer else scheme.secondaryContainer) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.card_bill_of, date), style = MaterialTheme.typography.bodyMedium)
                    Text(f.money.format(Money(bill.leftMinor, currency)), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                }
                Button(onClick = onPay, modifier = Modifier.testTag("card_pay")) { Text(stringResource(R.string.card_pay)) }
            }
            if (bill.due != null && days != null) {
                val due = dayAndMonth(bill.due, f.locale)
                Text(
                    if (late) stringResource(R.string.card_bill_late, due)
                    else stringResource(R.string.card_bill_due, due) + " · " + if (days == 0L) stringResource(R.string.notice_due_today) else pluralStringResource(R.plurals.card_bill_in, days.toInt(), days.toInt()),
                    style = MaterialTheme.typography.bodyMedium, fontWeight = if (late) FontWeight.SemiBold else null,
                )
            }
            if (bill.paidMinor > 0) Text(stringResource(R.string.card_bill_partly, f.money.format(Money(bill.paidMinor, currency)), f.money.format(Money(bill.totalMinor, currency))), style = MaterialTheme.typography.bodySmall)
            if (bill.nextMinor > 0) Text(stringResource(R.string.card_bill_next, f.money.format(Money(bill.nextMinor, currency))), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
internal fun SheetFrame(tag: String, title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = sheetColor()) {
        Column(
            Modifier.semantics { testTagsAsResourceId = true }.imePadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 20.dp).testTag(tag),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            content()
        }
    }

/** Looks like the amount field above it, but opens a choice. */
@Composable
internal fun PickField(label: String, value: String, tag: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(onClick, Modifier.fillMaxWidth().semantics { role = Role.DropdownList }.testTag(tag), shape = MaterialTheme.shapes.extraSmall, color = androidx.compose.ui.graphics.Color.Transparent, contentColor = scheme.onSurface, border = BorderStroke(1.dp, scheme.outline)) {
        Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.bodyLarge)
            }
            Icon(Icons.Filled.ArrowDropDown, null)
        }
    }
}

@Composable
private fun PaySheet(s: AccountSheetsViewModel.Pay, onSave: (AccountWithBalance, Long, Long, LocalDate) -> Unit, onClose: () -> Unit) {
    val f = LocalFormatting.current
    val a = s.card.account
    val currency = CurrencyCode(a.currency)
    val today = LocalToday.current
    val bill = s.bill?.leftMinor ?: 0
    val all = (-s.card.balanceMinor).coerceAtLeast(0)
    fun typed(minor: Long) = if (minor > 0) f.exact.forEditing(Money(minor, currency)) else ""
    var text by rememberSaveable { mutableStateOf(typed(if (bill > 0) bill else all)) }
    var other by rememberSaveable { mutableStateOf(false) }
    var from by rememberSaveable { mutableLongStateOf(s.usual) }
    var date by rememberSaveable { mutableIntStateOf(DayKey.of(today)) }
    var picking by rememberSaveable { mutableStateOf("") }
    val minor = (AmountParser.parse(text, currency, f.exact.decimalSeparator) as? AmountParser.Result.Ok)?.money?.minor?.takeIf { it > 0 }
    val source = s.from.firstOrNull { it.account.id == from }
    SheetFrame("pay_sheet", a.icon + "  " + stringResource(R.string.card_pay_title, a.name), onClose) {
        Text(stringResource(R.string.card_pay_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (all > 0) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (bill > 0) FilterChip(!other && minor == bill, { other = false; text = typed(bill) }, { Text(stringResource(R.string.card_pay_bill) + " " + f.money.format(Money(bill, currency))) }, Modifier.testTag("pay_bill"))
            if (all != bill) FilterChip(!other && minor == all, { other = false; text = typed(all) }, { Text(stringResource(R.string.card_pay_all) + " " + f.money.format(Money(all, currency))) }, Modifier.testTag("pay_all"))
            FilterChip(other || (minor != bill && minor != all), { other = true; text = "" }, { Text(stringResource(R.string.card_pay_other)) }, Modifier.testTag("pay_other"))
        }
        OutlinedTextField(
            text, { text = it }, label = { Text(stringResource(R.string.loan_amount)) }, singleLine = true, suffix = { Text(currency.code) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth().testTag("pay_amount"),
        )
        if (s.from.isEmpty()) Text("⚠️ " + stringResource(R.string.card_pay_no_account, currency.code), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        else PickField(stringResource(R.string.card_pay_from), source?.let { it.account.icon + "  " + it.account.name + " · " + f.money.format(Money(it.balanceMinor, currency)) }.orEmpty(), "pay_from") { picking = "from" }
        PickField(stringResource(R.string.loan_date), dateLabel(DayKey.toDate(date)), "pay_date") { picking = "date" }
        Text(stringResource(R.string.card_pay_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(
            onClick = { if (minor != null && source != null) onSave(s.card, source.account.id, minor, DayKey.toDate(date)) }, enabled = minor != null && source != null,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("pay_save"),
        ) { Text(stringResource(R.string.card_pay_save)) }
    }
    when (picking) {
        "from" -> ChoiceSheet(stringResource(R.string.card_pay_from), s.from, source, { it.account.icon + " " + it.account.name }, { from = it.account.id }, { picking = "" }, note = { f.money.format(Money(it.balanceMinor, currency)) })
        "date" -> DatePickDialog(DayKey.toDate(date), { date = DayKey.of(it); picking = "" }, { picking = "" })
    }
}

@Composable
private fun CorrectSheet(s: AccountWithBalance, onSave: (AccountWithBalance, Long, Boolean, String) -> Unit, onClose: () -> Unit) {
    val f = LocalFormatting.current
    val a = s.account
    val currency = CurrencyCode(a.currency)
    // A card's balance is what's owed: people read "18,650 due" there, not a minus.
    val card = a.type == AccountType.CREDIT_CARD
    var text by rememberSaveable { mutableStateOf("") }
    var asEntry by rememberSaveable { mutableStateOf(false) }
    val target = (AmountParser.parse(text, currency, f.exact.decimalSeparator) as? AmountParser.Result.Ok)?.money?.minor?.let { if (card) -it else it }
    val diff = target?.let { runCatching { Math.subtractExact(it, s.balanceMinor) }.getOrNull() }
    val note = stringResource(R.string.balance_note)
    SheetFrame("correct_sheet", a.icon + "  " + stringResource(R.string.balance_title, a.name), onClose) {
        OutlinedTextField(
            text, { text = it }, singleLine = true, suffix = { Text(currency.code) },
            label = { Text(stringResource(when (a.type) { AccountType.CREDIT_CARD -> R.string.balance_ask_card; AccountType.CASH -> R.string.balance_ask_cash; else -> R.string.balance_ask })) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth().testTag("correct_amount"),
        )
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Line(stringResource(R.string.balance_in_app), f.money.format(Money(if (card) -s.balanceMinor else s.balanceMinor, currency)), null)
                Line(
                    stringResource(R.string.balance_diff), if (diff == null) "–" else f.money.format(Money(if (card) -diff else diff, currency)),
                    when { diff == null || diff == 0L -> null; diff < 0 -> expenseColor(); else -> incomeColor() },
                )
            }
        }
        if (diff == 0L) Text("✓ " + stringResource(R.string.balance_same), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        else {
            ChoiceCard(stringResource(R.string.balance_only), !asEntry, Modifier.fillMaxWidth().testTag("correct_only"), "⚖️", stringResource(R.string.balance_only_hint)) { asEntry = false }
            ChoiceCard(
                stringResource(if ((diff ?: -1) < 0) R.string.balance_expense else R.string.balance_income), asEntry, Modifier.fillMaxWidth().testTag("correct_entry"), "🧾",
                if (diff == null) stringResource(R.string.balance_add_hint_plain) else stringResource(R.string.balance_add_hint, f.money.format(Money(Math.abs(diff), currency))),
            ) { asEntry = true }
        }
        Button(
            onClick = { if (target != null) onSave(s, target, asEntry, note) }, enabled = diff != null && diff != 0L,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("correct_save"),
        ) { Text(stringResource(R.string.balance_correct)) }
    }
}

@Composable
private fun Line(label: String, value: String, color: androidx.compose.ui.graphics.Color?) = Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
    Box(Modifier.weight(1f)) { Text(label, style = MaterialTheme.typography.bodyLarge) }
    Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = color ?: androidx.compose.ui.graphics.Color.Unspecified)
}
