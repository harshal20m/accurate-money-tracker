package com.androidwalesir.accuratemoneytracker.ui.feature.lending

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.domain.Upi
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.GroupCard
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.NavRow
import com.androidwalesir.accuratemoneytracker.ui.components.SwitchRow
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.SheetFrame
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.dayAndMonth
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Money somebody still owes the user. [day]: yyyyMMdd, when it was lent. */
@Serializable
data class AskFor(val name: String, val minor: Long, val currency: String, val what: String? = null, val day: Int? = null)

/** Asking friends for money, hosted once in the main screen. The user sends the message; the app never moves money. */
@HiltViewModel
class AskViewModel @Inject constructor(private val saved: SavedStateHandle, private val prefs: UserPrefsRepository) : ViewModel() {
    data class Ui(val people: List<AskFor> = emptyList(), val upiId: String = "", val upiName: String = "")

    val ui = combine(saved.getStateFlow<String?>(ASK, null), prefs.prefs) { s, p -> Ui(s?.let { Json.decodeFromString<List<AskFor>>(it) }.orEmpty(), p.upiId, p.upiName) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Ui())

    fun open(people: List<AskFor>) { if (people.isNotEmpty()) saved[ASK] = Json.encodeToString(people) }
    fun close() { saved[ASK] = null }
    fun setUpi(id: String, name: String) = viewModelScope.launch { prefs.setUpi(id.trim(), name.trim()) }

    private companion object { const val ASK = "ask_for" }
}

@Composable
fun AskSheet(vm: AskViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    if (ui.people.isEmpty()) return
    var whom by rememberSaveable { mutableIntStateOf(0) }
    val ask = ui.people.getOrNull(whom) ?: ui.people.first()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val amount = LocalFormatting.current.exact.let { f -> Money(ask.minor, CurrencyCode(ask.currency)).let { if (it.toMajor().stripTrailingZeros().scale() <= 0) f.formatWhole(it) else f.format(it) } }
    val upi = ask.currency == Upi.CURRENCY
    var code by rememberSaveable { mutableStateOf(true) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val hasId = upi && ui.upiId.isNotEmpty()
    val withCode = hasId && code

    val about = listOfNotNull(ask.what, ask.day?.let { dayAndMonth(DayKey.toDate(it), LocalFormatting.current.locale) }).joinToString(", ")
    val ready = listOfNotNull(
        if (ask.what != null) stringResource(R.string.ask_open_for, ask.name, amount, about) else stringResource(R.string.ask_open, ask.name, amount),
        if (withCode) stringResource(R.string.ask_scan, ui.upiId) else if (hasId) stringResource(R.string.ask_pay_to, ui.upiId) else null,
        stringResource(R.string.ask_thanks),
    ).joinToString(" ")
    // Their own words stay, whatever is switched on below.
    var own by rememberSaveable(whom) { mutableStateOf<String?>(null) }
    val text = own ?: ready
    val payTo = stringResource(R.string.ask_picture_pay, ui.upiName.ifEmpty { ui.upiId })
    val scan = stringResource(R.string.ask_picture_scan)

    SheetFrame("ask_sheet", "💬 " + stringResource(R.string.ask_title, ask.name, amount), vm::close) {
        Text(stringResource(R.string.ask_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (ui.people.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ui.people.forEachIndexed { i, p -> FilterChip(i == whom, { whom = i }, { Text(p.name) }, Modifier.testTag("ask_person")) }
        }
        OutlinedTextField(
            text, { own = it }, Modifier.fillMaxWidth().testTag("ask_message"), label = { Text(stringResource(R.string.ask_message)) }, minLines = 3, maxLines = 8,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        if (upi) GroupCard(edge = 0.dp) {
            if (hasId) {
                SwitchRow("🔳", stringResource(R.string.ask_code), code, { code = it }, Modifier.testTag("ask_code"), subtitle = stringResource(R.string.ask_code_hint))
                GroupDivider()
            }
            NavRow(
                "🏷️", if (hasId) stringResource(R.string.ask_my_id, ui.upiId) else stringResource(R.string.ask_add_id), { editing = true }, Modifier.testTag("ask_id"),
                subtitle = stringResource(if (hasId) R.string.ask_id_hint else R.string.ask_add_id_hint),
            )
        }
        Button(
            onClick = {
                scope.launch {
                    val picture = if (!withCode) null else withContext(Dispatchers.Default) {
                        val note = ask.what.orEmpty()
                        AskPicture.draw(payTo, amount, ui.upiId, scan, Upi.link(ui.upiId, ui.upiName, ask.minor, note))
                    }
                    if (send(context, text, picture)) vm.close()
                }
            },
            enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("ask_send"),
        ) { Text(stringResource(R.string.ask_send)) }
        Text(stringResource(R.string.ask_never), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
    if (editing) UpiSheet(ui, { id, name -> vm.setUpi(id, name); editing = false }) { editing = false }
}

/** The user's own UPI ID; empty takes it away again. */
@Composable
private fun UpiSheet(ui: AskViewModel.Ui, onSave: (String, String) -> Unit, onClose: () -> Unit) {
    var id by rememberSaveable { mutableStateOf(ui.upiId) }
    var name by rememberSaveable { mutableStateOf(ui.upiName) }
    val typed = id.trim()
    val wrong = typed.isNotEmpty() && !Upi.isId(typed)
    SheetFrame("upi_sheet", "🏷️ " + stringResource(R.string.upi_title), onClose) {
        Text(stringResource(R.string.upi_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            id, { id = it.filterNot(Char::isWhitespace) }, Modifier.fillMaxWidth().testTag("upi_id"), singleLine = true, label = { Text(stringResource(R.string.upi_id)) }, placeholder = { Text("name@bank") },
            isError = wrong && '@' in typed, supportingText = { Text(stringResource(if (wrong && '@' in typed) R.string.upi_wrong else R.string.upi_check)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false),
        )
        OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth().testTag("upi_name"), singleLine = true, label = { Text(stringResource(R.string.upi_name)) }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
        Button({ onSave(typed, name) }, Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("upi_save"), enabled = !wrong && (typed.isNotEmpty() || ui.upiId.isNotEmpty())) { Text(stringResource(R.string.action_save)) }
    }
}

/** Opens the share sheet with the message, and the picture if there is one. */
private suspend fun send(context: Context, text: String, picture: Bitmap?): Boolean {
    val intent = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, text)
    if (picture == null) intent.setType("text/plain") else {
        val file = withContext(Dispatchers.IO) {
            File(context.cacheDir, "share").apply { mkdirs() }.resolve("pay-me.png").also { f -> f.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        intent.setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).clipData = ClipData.newRawUri(null, uri)
    }
    return runCatching { context.startActivity(Intent.createChooser(intent, null)) }.isSuccess
}

/** The picture a friend gets: whom to pay, how much, and the code that fills it in. The same in every design, so that it scans. */
internal object AskPicture {
    const val WIDTH = 1080
    const val HEIGHT = 1400

    fun draw(title: String, amount: String, id: String, hint: String, link: String): Bitmap {
        val bitmap = createBitmap(WIDTH, HEIGHT)
        val c = Canvas(bitmap)
        c.drawColor(0xFFF6EFDF.toInt())
        text(c, title, 130f, 54f, false, 0xFF4A3B20.toInt())
        text(c, amount, 268f, 124f, true, 0xFF2A1F08.toInt())

        val code = QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 4, EncodeHintType.CHARACTER_SET to "UTF-8"))
        // Whole pixels for each square, or the edges blur.
        val cell = 820 / code.width
        val size = cell * code.width
        val left = (WIDTH - size) / 2
        val top = 340 + (820 - size) / 2
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        c.drawRoundRect(left - 16f, top - 16f, left + size + 16f, top + size + 16f, 48f, 48f, paint)
        paint.isAntiAlias = false
        paint.color = 0xFF000000.toInt()
        for (y in 0 until code.height) for (x in 0 until code.width) if (code[x, y]) {
            c.drawRect((left + x * cell).toFloat(), (top + y * cell).toFloat(), (left + (x + 1) * cell).toFloat(), (top + (y + 1) * cell).toFloat(), paint)
        }
        text(c, id, 1262f, 52f, true, 0xFF2A1F08.toInt())
        text(c, hint, 1336f, 42f, false, 0xFF6B5C3E.toInt())
        return bitmap
    }

    private fun text(c: Canvas, s: String, y: Float, size: Float, bold: Boolean, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; textAlign = Paint.Align.CENTER; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
        val room = WIDTH - 120f
        if (p.measureText(s) > room) p.textSize = size * room / p.measureText(s)
        c.drawText(s, WIDTH / 2f, y, p)
    }
}
