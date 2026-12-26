package com.androidwalesir.accuratemoneytracker.ui.feature.addtx

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.locale.RegionDefaults
import com.androidwalesir.accuratemoneytracker.core.money.AmountParser
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.AccountRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.domain.Favourite
import com.androidwalesir.accuratemoneytracker.domain.Favourites
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.EmojiField
import com.androidwalesir.accuratemoneytracker.ui.components.GroupCard
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.GroupLabel
import com.androidwalesir.accuratemoneytracker.ui.components.OptionDialog
import com.androidwalesir.accuratemoneytracker.ui.components.RowIcon
import com.androidwalesir.accuratemoneytracker.ui.components.ToastCenter
import com.androidwalesir.accuratemoneytracker.ui.components.ToastHost
import com.androidwalesir.accuratemoneytracker.ui.components.rowColors
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.PickField
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.SheetFrame
import com.androidwalesir.accuratemoneytracker.ui.feature.categories.categoryName
import com.androidwalesir.accuratemoneytracker.ui.moneyFormatter
import com.androidwalesir.accuratemoneytracker.ui.theme.sheetColor
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What the form for a favourite holds. [amount] is as typed; [minor] and [currency] what it was filled from. */
@Serializable
data class FavouriteForm(
    val id: Long = 0, val name: String = "", val icon: String = "", val minor: Long? = null, val currency: String = "", val ask: Boolean = false,
    val accountId: Long = 0, val categoryId: Long = 0, val paymentMode: String? = null, val shop: Boolean = false,
) {
    companion object {
        fun from(f: Favourite) = FavouriteForm(f.id, f.name, f.icon, f.amountMinor, f.currency, f.amountMinor == null, f.accountId, f.categoryId, f.paymentMode, f.shop)
        /** An entry that is made again and again. */
        fun from(t: TransactionEntity): FavouriteForm {
            val shop = t.note.isNullOrBlank() && !t.merchant.isNullOrBlank()
            val name = (if (shop) t.merchant else t.note).orEmpty().trim()
            return FavouriteForm(0, name, Favourites.iconFor(name), t.amountMinor, t.currency, false, t.accountId, t.categoryId ?: 0, t.paymentMode, shop)
        }
    }
}

/** The list of favourites and the form for one, hosted once in the main screen. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FavouritesViewModel @Inject constructor(
    private val saved: SavedStateHandle,
    private val prefs: UserPrefsRepository,
    accounts: AccountRepository,
    categories: CategoryRepository,
    private val tx: TransactionRepository,
    private val toasts: ToastCenter,
    private val clock: Clock,
    @param:ApplicationContext private val app: Context,
) : ViewModel() {
    data class Ui(
        val list: List<Favourite> = emptyList(), val often: List<Favourites.Suggestion> = emptyList(), val accounts: List<AccountEntity> = emptyList(),
        val categories: List<CategoryEntity> = emptyList(), val paymentModes: List<String> = emptyList(), val read: Boolean = false,
    )

    val listOpen = saved.getStateFlow(LIST, false)
    val form = saved.getStateFlow<String?>(FORM, null).map { s -> s?.let { Json.decodeFromString<FavouriteForm>(it) } }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val recent = listOpen.flatMapLatest { open ->
        flow { emit(if (open) LocalDate.now(clock).let { tx.rowsBetween(DayKey.toDate(Favourites.firstDay(it)), it) } else emptyList()) }
    }

    val ui = combine(prefs.prefs, accounts.observeActive(), categories.observeAll(), recent) { p, a, c, rows ->
        val here = a.map { it.id }.toSet()
        val known = c.map { it.id }.toSet()
        val often = Favourites.often(rows, p.favourites).filter { it.favourite.accountId in here && it.favourite.categoryId in known }
        Ui(p.favourites, often, a, c, RegionDefaults.paymentModesFor(p.region), read = true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Ui())

    fun openList() { saved[LIST] = true }
    fun closeList() { saved[LIST] = false }
    fun edit(f: FavouriteForm) { saved[FORM] = Json.encodeToString(f) }
    fun closeForm() { saved[FORM] = null }

    /** With the account used last; the category is for the user to choose. */
    fun new() { viewModelScope.launch {
        val last = prefs.prefs.first().lastUsedAccountId
        val all = ui.value.accounts
        edit(FavouriteForm(accountId = (all.firstOrNull { it.id == last } ?: all.firstOrNull())?.id ?: 0))
    } }

    fun put(f: Favourite) {
        if (form.value == null && !listOpen.value) return // a second tap
        closeForm()
        viewModelScope.launch {
            prefs.updateFavourites { Favourites.put(it, f) }
            toasts.saved(R.string.fav_saved, f.name)
        }
    }

    fun remove(id: Long) {
        closeForm()
        viewModelScope.launch {
            val before = prefs.prefs.first().favourites
            val gone = before.firstOrNull { it.id == id } ?: return@launch
            prefs.updateFavourites { l -> l.filterNot { it.id == id } }
            toasts.show(com.androidwalesir.accuratemoneytracker.ui.components.ToastKind.DELETED, R.string.fav_removed, detail = gone.name, onUndo = {
                prefs.updateFavourites { l -> if (l.any { it.id == id } || l.size >= Favourites.MAX) l else Favourites.ordered(l + gone, before.map { it.id }) }
            })
        }
    }

    fun order(ids: List<Long>) { viewModelScope.launch { prefs.updateFavourites { Favourites.ordered(it, ids) } } }

    suspend fun editable(m: Money): String = app.moneyFormatter(prefs.prefs.first().region).forEditing(m)

    private companion object { const val LIST = "favourites_open"; const val FORM = "favourite_form" }
}

@Composable
fun favouriteName(f: Favourite, categories: List<CategoryEntity>): String =
    f.name.ifBlank { categories.firstOrNull { it.id == f.categoryId }?.let { categoryName(it) } ?: stringResource(R.string.tx_uncategorized) }

private fun iconOf(f: Favourite, categories: List<CategoryEntity>): String = f.icon.ifBlank { categories.firstOrNull { it.id == f.categoryId }?.icon ?: "⭐" }

/** On top of the add sheet: a tap on one saves it. */
@Composable
internal fun FavouriteStrip(list: List<Favourite>, categories: List<CategoryEntity>, onUse: (Favourite) -> Unit, onEdit: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val money = LocalFormatting.current.money
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("⭐ " + stringResource(R.string.fav_strip), Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.labelLarge, color = scheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(R.string.action_edit), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onEdit).padding(horizontal = 12.dp, vertical = 8.dp).testTag("fav_edit"),
            )
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (f in list) Surface({ onUse(f) }, Modifier.testTag("fav_use"), shape = RoundedCornerShape(18.dp), color = scheme.secondaryContainer, contentColor = scheme.onSecondaryContainer) {
                Row(Modifier.heightIn(min = 52.dp).padding(start = 12.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(iconOf(f, categories), style = MaterialTheme.typography.titleLarge)
                    Column(Modifier.widthIn(max = 140.dp)) {
                        Text(favouriteName(f, categories), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(amountOf(f, money), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun amountOf(f: Favourite, money: com.androidwalesir.accuratemoneytracker.core.money.MoneyFormatter) =
    f.amountMinor?.let { money.format(Money(it, CurrencyCode(f.currency))) } ?: stringResource(R.string.fav_ask_short)

@Composable
fun FavouriteSheets(vm: FavouritesViewModel) {
    val open by vm.listOpen.collectAsStateWithLifecycle()
    val form by vm.form.collectAsStateWithLifecycle()
    if (!open && form == null) return
    val ui by vm.ui.collectAsStateWithLifecycle()
    if (!ui.read) return
    if (open) FavouriteList(ui, vm)
    form?.let { FavouriteEdit(it, ui, vm) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FavouriteList(ui: FavouritesViewModel.Ui, vm: FavouritesViewModel) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // As in DaySheet: a list that changes while the sheet is closing would leave an invisible window behind.
    LaunchedEffect(state) {
        snapshotFlow { state.currentValue }.dropWhile { it == SheetValue.Hidden }.first { it == SheetValue.Hidden }
        vm.closeList()
    }
    val scheme = MaterialTheme.colorScheme
    val money = LocalFormatting.current.money
    ModalBottomSheet(onDismissRequest = vm::closeList, sheetState = state, containerColor = sheetColor()) {
        Box(Modifier.semantics { testTagsAsResourceId = true }) {
            Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 20.dp).testTag("fav_sheet")) {
                Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)) {
                    Text("⭐ " + stringResource(R.string.fav_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
                    Text(stringResource(R.string.fav_hint, Favourites.MAX), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
                if (ui.list.isNotEmpty()) GroupCard { Sortable(ui, vm) }
                if (ui.often.isNotEmpty() && ui.list.size < Favourites.MAX) {
                    GroupLabel("💡 " + stringResource(R.string.fav_often))
                    GroupCard {
                        ui.often.forEachIndexed { i, s ->
                            if (i > 0) GroupDivider()
                            val name = favouriteName(s.favourite, ui.categories)
                            ListItem(
                                leadingContent = { RowIcon(iconOf(s.favourite, ui.categories)) },
                                headlineContent = { Text(name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = { Text(amountOf(s.favourite, money) + " · " + pluralStringResource(R.plurals.fav_times, s.times, s.times)) },
                                trailingContent = { OutlinedButton({ vm.put(s.favourite) }, Modifier.testTag("fav_take")) { Text(stringResource(R.string.fav_add)) } },
                                colors = rowColors(),
                            )
                        }
                    }
                }
                Button(vm::new, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp).heightIn(min = 52.dp).testTag("fav_new"), enabled = ui.list.size < Favourites.MAX) {
                    Text("+ " + stringResource(R.string.fav_new))
                }
            }
            Box(Modifier.matchParentSize()) { ToastHost(Modifier.align(Alignment.TopCenter), inSheet = true) }
        }
    }
}

/** The favourites; a tap opens one, the lines on the right move it. */
@Composable
private fun Sortable(ui: FavouritesViewModel.Ui, vm: FavouritesViewModel) {
    var order by remember(ui.list) { mutableStateOf(ui.list) }
    var dragged by remember { mutableStateOf<Long?>(null) }
    var shift by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableIntStateOf(1) }
    val money = LocalFormatting.current.money
    val scheme = MaterialTheme.colorScheme
    fun move(id: Long, by: Int): Boolean {
        val from = order.indexOfFirst { it.id == id }
        if (from < 0 || from + by !in order.indices) return false
        order = order.toMutableList().apply { add(from + by, removeAt(from)) }
        return true
    }
    val up = stringResource(R.string.fav_up)
    val down = stringResource(R.string.fav_down)
    order.forEachIndexed { i, f ->
        key(f.id) {
            val drag by rememberUpdatedState { dy: Float ->
                shift += dy
                if (shift > height / 2f && move(f.id, 1)) shift -= height
                if (shift < -height / 2f && move(f.id, -1)) shift += height
            }
            val drop by rememberUpdatedState { dragged = null; shift = 0f; vm.order(order.map { it.id }) }
            Column(
                Modifier.onSizeChanged { height = it.height }.zIndex(if (dragged == f.id) 1f else 0f)
                    .graphicsLayer { translationY = if (dragged == f.id) shift else 0f; alpha = if (dragged == f.id) 0.85f else 1f },
            ) {
                if (i > 0) GroupDivider()
                ListItem(
                    leadingContent = { RowIcon(iconOf(f, ui.categories)) },
                    headlineContent = { Text(favouriteName(f, ui.categories), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        val category = ui.categories.firstOrNull { it.id == f.categoryId }?.let { categoryName(it) } ?: stringResource(R.string.tx_uncategorized)
                        val account = ui.accounts.firstOrNull { it.id == f.accountId }?.name ?: stringResource(R.string.tx_choose_account)
                        Text("$category · $account", maxLines = 2, overflow = TextOverflow.Ellipsis)
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(amountOf(f, money), style = if (f.amountMinor == null) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleSmall, color = if (f.amountMinor == null) scheme.onSurfaceVariant else scheme.onSurface)
                            Box(
                                Modifier.size(48.dp).testTag("fav_handle").pointerInput(f.id) {
                                    detectVerticalDragGestures(onDragStart = { dragged = f.id; shift = 0f }, onDragEnd = { drop() }, onDragCancel = { drop() }) { change, dy -> change.consume(); drag(dy) }
                                },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Filled.Menu, null, Modifier.size(20.dp), tint = scheme.onSurfaceVariant) }
                        }
                    },
                    colors = rowColors(),
                    modifier = Modifier.testTag("fav_row").clickable { vm.edit(FavouriteForm.from(f)) }.semantics {
                        customActions = listOfNotNull(
                            CustomAccessibilityAction(up) { move(f.id, -1).also { if (it) drop() } }.takeIf { i > 0 },
                            CustomAccessibilityAction(down) { move(f.id, 1).also { if (it) drop() } }.takeIf { i < order.lastIndex },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun FavouriteEdit(start: FavouriteForm, ui: FavouritesViewModel.Ui, vm: FavouritesViewModel) {
    val formatting = LocalFormatting.current
    var name by rememberSaveable { mutableStateOf(start.name) }
    var icon by rememberSaveable { mutableStateOf(start.icon) }
    var ask by rememberSaveable { mutableStateOf(start.ask) }
    var amount by rememberSaveable { mutableStateOf<String?>(null) }
    var account by rememberSaveable { mutableStateOf(start.accountId.takeIf { id -> ui.accounts.any { it.id == id } }) }
    var category by rememberSaveable { mutableStateOf(start.categoryId.takeIf { id -> ui.categories.any { it.id == id } }) }
    var mode by rememberSaveable { mutableStateOf(start.paymentMode) }
    var pick by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { if (amount == null) amount = start.minor?.let { vm.editable(Money(it, CurrencyCode(start.currency))) }.orEmpty() }

    // Until one is chosen, the name says it: petrol is fuel.
    val cat = ui.categories.firstOrNull { it.id == category } ?: Favourites.categoryKey(name)?.let { k -> ui.categories.firstOrNull { it.nameResKey == k } }
    val acc = ui.accounts.firstOrNull { it.id == account }
    val currency = acc?.currency?.let(::CurrencyCode)
    val money = currency?.let { (AmountParser.parse(amount.orEmpty(), it, formatting.money.decimalSeparator) as? AmountParser.Result.Ok)?.money }?.takeIf { it.minor > 0 }
    val guess = icon.ifBlank { Favourites.iconFor(name) }.ifBlank { cat?.icon ?: "⭐" }

    SheetFrame("fav_form", stringResource(if (start.id == 0L) R.string.fav_new else R.string.fav_change), vm::closeForm) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            EmojiField(guess, { icon = it }, Modifier.width(88.dp).testTag("fav_icon"), label = stringResource(R.string.field_icon_short))
            OutlinedTextField(
                name, { name = it.take(40) }, Modifier.weight(1f).testTag("fav_name"), singleLine = true,
                label = { Text(stringResource(R.string.field_name)) }, placeholder = { Text(cat?.let { categoryName(it) } ?: stringResource(R.string.fav_name_example)) },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!ask, { ask = false }, { Text(stringResource(R.string.fav_fixed)) }, Modifier.testTag("fav_fixed"))
            FilterChip(ask, { ask = true }, { Text(stringResource(R.string.fav_ask)) }, Modifier.testTag("fav_ask"))
        }
        if (!ask) OutlinedTextField(
            amount.orEmpty(), { amount = it }, Modifier.fillMaxWidth().testTag("fav_amount"), singleLine = true,
            label = { Text(stringResource(R.string.recurring_amount, currency?.code ?: "…")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        PickField(stringResource(R.string.field_category), cat?.let { "${it.icon} ${categoryName(it)}" } ?: stringResource(R.string.fav_choose), "fav_category") { pick = "category" }
        PickField(stringResource(R.string.field_account), acc?.let { "${it.icon} ${it.name}" } ?: stringResource(R.string.tx_choose_account), "fav_account") { pick = "account" }
        if (ui.paymentModes.isNotEmpty()) PaymentModes(ui.paymentModes, mode) { mode = it }
        Button(
            onClick = {
                if (cat != null && acc != null) vm.put(
                    Favourite(
                        start.id, name.trim(), if (guess == cat.icon) "" else guess, if (cat.type == CategoryType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE,
                        money?.minor?.takeIf { !ask }, acc.currency, acc.id, cat.id, mode, start.shop && name.trim() == start.name,
                    ),
                )
            },
            enabled = cat != null && acc != null && (ask || money != null), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("fav_save"),
        ) { Text(stringResource(R.string.action_save)) }
        if (start.id != 0L) OutlinedButton({ vm.remove(start.id) }, Modifier.fillMaxWidth().testTag("fav_delete")) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
    }
    when (pick) {
        "category" -> {
            val tree = ui.categories.filter { it.parentId == null }.sortedWith(compareBy({ it.type }, { it.sortOrder })).flatMap { p -> listOf(p) + ui.categories.filter { it.parentId == p.id } }
            OptionDialog(stringResource(R.string.field_category), tree, cat, { c: CategoryEntity -> (if (c.parentId != null) "    " else "") + "${c.icon} ${categoryName(c)}" }, { category = it.id }, { pick = null })
        }
        "account" -> OptionDialog(stringResource(R.string.tx_choose_account), ui.accounts, acc, { a: AccountEntity -> "${a.icon} ${a.name} · ${a.currency}" }, { account = it.id }, { pick = null })
    }
}
