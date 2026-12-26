package com.androidwalesir.accuratemoneytracker.ui.feature.year

import android.animation.ValueAnimator
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.data.repo.StatsFilter
import com.androidwalesir.accuratemoneytracker.data.repo.StatsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.domain.YearReview
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.EmptyState
import com.androidwalesir.accuratemoneytracker.ui.components.GroupCard
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.HeroCard
import com.androidwalesir.accuratemoneytracker.ui.components.LocalToday
import com.androidwalesir.accuratemoneytracker.ui.components.NavRow
import com.androidwalesir.accuratemoneytracker.ui.components.Tone
import com.androidwalesir.accuratemoneytracker.ui.navigation.YearRoute
import com.androidwalesir.accuratemoneytracker.data.prefs.ScreenAnimation
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlin.math.hypot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [review] null after loading: too few entries for a story. */
data class YearUi(val loading: Boolean = true, val review: YearReview? = null, val categories: Map<Long, CategoryEntity> = emptyMap(), val base: CurrencyCode? = null, val still: Boolean = false)

@HiltViewModel
class YearViewModel @Inject constructor(handle: SavedStateHandle, stats: StatsRepository, categories: CategoryRepository, private val prefs: UserPrefsRepository, clock: Clock) : ViewModel() {
    private val year = handle.toRoute<YearRoute>().year

    /** Read once: a story doesn't change while it's told. */
    val state: StateFlow<YearUi> = flow {
        val p = prefs.prefs.first()
        val rows = stats.get(StatsFilter(DateRange(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))))
        emit(YearUi(false, YearReview.of(rows, year, LocalDate.now(clock)), categories.observeAll(includeArchived = true).first().associateBy { it.id }, p.baseCurrency, p.screenAnimation == ScreenAnimation.NONE))
    }.stateIn(viewModelScope, SharingStarted.Lazily, YearUi())

    fun watched() = viewModelScope.launch { prefs.setYearSeen(year) }
}

/** The years that have a story, and the one the calendar offers around New Year until it was watched or put away. */
@HiltViewModel
class YearOfferViewModel @Inject constructor(transactions: TransactionRepository, private val prefs: UserPrefsRepository) : ViewModel() {
    data class Years(val all: List<Int> = emptyList(), val seen: Int = 0)

    val years: StateFlow<Years> = combine(transactions.observeMonthTotals(), prefs.prefs) { months, p ->
        Years(months.groupBy { it.month / 100 }.filter { (_, l) -> l.sumOf { it.count } >= YearReview.MIN_ENTRIES && l.any { it.expenseMinor > 0 } }.keys.sortedDescending(), p.yearSeen)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Years())

    fun hide(year: Int) = viewModelScope.launch { prefs.setYearSeen(year) }
}

/** On the calendar from 20 December to the end of January. */
@Composable
fun YearOfferCard(onOpen: (Int) -> Unit, vm: YearOfferViewModel = hiltViewModel()) {
    val s by vm.years.collectAsStateWithLifecycle()
    val year = YearReview.offered(LocalToday.current)?.takeIf { it in s.all && it > s.seen } ?: return
    HeroCard(Modifier.fillMaxWidth().testTag("year_offer"), Tone.PRIMARY, onClick = { onOpen(year) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🎉", style = MaterialTheme.typography.headlineMedium)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(stringResource(R.string.year_title, year.toString()), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.year_offer), style = MaterialTheme.typography.bodyMedium)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
            IconButton(onClick = { vm.hide(year) }, modifier = Modifier.testTag("year_hide")) { Icon(Icons.Filled.Close, stringResource(R.string.year_hide)) }
        }
    }
}

/** Under Insights → Reports, all year. */
@Composable
fun YearRows(onOpen: (Int) -> Unit, modifier: Modifier, vm: YearOfferViewModel = hiltViewModel()) {
    val s by vm.years.collectAsStateWithLifecycle()
    val now = LocalToday.current.year
    val years = s.all.filter { it <= now }.take(3).ifEmpty { return }
    GroupCard(modifier, title = null) {
        years.forEachIndexed { i, y ->
            if (i > 0) GroupDivider()
            NavRow("🎉", stringResource(R.string.year_title, y.toString()), { onOpen(y) }, Modifier.testTag("year_open_$y"), subtitle = stringResource(if (y == now) R.string.year_so_far else R.string.year_watch))
        }
    }
}

/** "Your year in money": pages that play by themselves. Tap right or left to move, hold to stop. */
@Composable
fun YearScreen(onBack: () -> Unit, vm: YearViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val res = LocalResources.current
    val f = LocalFormatting.current
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        val bars = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val strip = activity?.window?.isNavigationBarContrastEnforced; val light = bars?.isAppearanceLightNavigationBars
        // Only the bar on top: without the one below, Android first shows a notice about full screen.
        bars?.hide(WindowInsetsCompat.Type.statusBars()); activity?.window?.isNavigationBarContrastEnforced = false
        onDispose { bars?.show(WindowInsetsCompat.Type.statusBars()); if (strip != null) activity.window.isNavigationBarContrastEnforced = strip; if (light != null) bars.isAppearanceLightNavigationBars = light }
    }
    // The falling balls, the font and the emojis take a moment: not on the main thread.
    val ready by produceState<Pair<YearStory, YearPainter>?>(null, s, f, res) {
        val review = s.review ?: return@produceState; val base = s.base ?: return@produceState
        value = withContext(Dispatchers.Default) { val story = YearStory(review, s.categories, res, f, base); val art = YearArt(context.assets).apply { load(story.emojis) }; story to YearPainter(story, art) }
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF1C1449)).testTag("year_screen")) {
        val r = ready
        if (r != null) Story(r.first, r.second, s.still || !ValueAnimator.areAnimatorsEnabled(), onEnd = vm::watched)
        else if (s.loading || s.review != null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color(0xFFFFC62E))
        else EmptyState("🌱", stringResource(R.string.year_too_little), Modifier.align(Alignment.Center))
        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.displayCutout).padding(top = 18.dp, end = 6.dp).testTag("year_close")) {
            Box(Modifier.clip(CircleShape).background(Color(0x33000000)).padding(6.dp)) { Icon(Icons.Filled.Close, stringResource(R.string.year_close), tint = Color.White) }
        }
    }
}

@Composable
private fun Story(story: YearStory, painter: YearPainter, still: Boolean, onEnd: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scenes = story.scenes
    var page by rememberSaveable { mutableIntStateOf(0) }
    var before by remember { mutableIntStateOf(-1) }
    var time by remember { mutableFloatStateOf(0f) }
    var timeBefore by remember { mutableFloatStateOf(0f) }
    var changed by remember { mutableFloatStateOf(1f) }
    var held by remember { mutableStateOf(false) }
    var amounts by rememberSaveable { mutableStateOf(false) }
    var shop by rememberSaveable { mutableStateOf(false) }
    val options = ShareOptions(amounts, shop)
    val scene = scenes[page.coerceIn(scenes.indices)]
    // Whoever listens decides themselves when to go on.
    val listens = remember { (context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager)?.isTouchExplorationEnabled == true }

    fun go(to: Int) {
        if (to !in scenes.indices || to == page) return
        before = if (still) -1 else page; timeBefore = time; changed = 0f; time = 0f; page = to
    }
    val window = LocalActivity.current?.window
    LaunchedEffect(scene) {
        if (scene == YearScene.SHARE) onEnd()
        if (window != null) WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = scene == YearScene.WHERE || scene == YearScene.KEPT
    }
    val buttons = WindowInsets.navigationBars.getBottom(LocalDensity.current).toFloat()
    LaunchedEffect(still) {
        if (still) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) withFrameNanos { now ->
            val dt = ((now - last) / 1e9f).coerceAtMost(.05f); last = now
            if (before >= 0) { changed += dt; timeBefore += dt; if (changed > CHANGE) before = -1 }
            if (!held) time += dt
            if (!listens && time > painter.seconds(scenes[page])) go(page + 1)
        }
    }
    val next = stringResource(R.string.year_next)
    val back = stringResource(R.string.action_back)
    Canvas(
        Modifier.fillMaxSize().testTag("year_story")
            .pointerInput(scenes) {
                detectTapGestures(
                    onPress = { held = true; tryAwaitRelease(); held = false },
                    // After holding, letting go isn't a tap.
                    onLongPress = { },
                    onTap = { if (it.x < size.width * .3f) go(page - 1) else go(page + 1) },
                )
            }
            .semantics {
                contentDescription = story.describe(scene, options); liveRegion = LiveRegionMode.Polite
                if (page < scenes.lastIndex) onClick(next) { go(page + 1); true }
                if (page > 0) customActions = listOf(CustomAccessibilityAction(back) { go(page - 1); true })
            },
    ) {
        val t = if (still) painter.poster(scene) else time
        fun page(which: YearScene, at: Float) = drawIntoCanvas { painter.draw(it.nativeCanvas, which, at, size.width, size.height - buttons, options, below = buttons) }
        if (before >= 0) {
            page(scenes[before], timeBefore)
            val high = size.height - buttons; val k = minOf(size.width / 400f, high / 868f); val from = Offset((size.width - 400 * k) / 2 + scene.fromX * k, (high - 868 * k) / 2 + scene.fromY * k)
            val p = (changed / CHANGE).coerceIn(0f, 1f); val e = if (p < .5f) 4 * p * p * p else 1 - (-2 * p + 2).let { it * it * it } / 2
            clipPath(Path().apply { addOval(Rect(from, hypot(size.width, size.height) * e)) }) { page(scene, t) }
        } else page(scene, t)
    }
    Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        scenes.forEachIndexed { i, sc ->
            Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(Color(0x80A59BB5)).drawBehind {
                val part = if (i < page || (i == page && (still || sc == YearScene.SHARE))) 1f else if (i > page) 0f else (time / painter.seconds(sc)).coerceIn(0f, 1f)
                drawRect(Color.White, size = Size(size.width * part, size.height))
            })
        }
    }
    // On a short, wide screen the buttons go beside the card, which fills the height.
    val wide = LocalConfiguration.current.run { screenWidthDp > screenHeightDp && screenHeightDp < 600 }
    if (scene == YearScene.SHARE) Box(Modifier.fillMaxSize(), contentAlignment = if (wide) Alignment.BottomEnd else Alignment.BottomCenter) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 24.dp, vertical = 14.dp).widthIn(max = if (wide) 220.dp else 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // With "Hide amounts" on there are none to show.
                if (!LocalFormatting.current.hideAmounts) Choice(stringResource(R.string.year_show_amounts), amounts, Modifier.weight(1f).testTag("year_amounts")) { amounts = it }
                if (story.shop != null) Choice(stringResource(R.string.year_show_shop), shop, Modifier.weight(1f).testTag("year_shop")) { shop = it }
            }
            Button(
                onClick = { scope.launch { share(context, painter, options, story.year) } }, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("year_share"),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1C1449)),
            ) { Text(stringResource(R.string.year_share), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun Choice(label: String, on: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    androidx.compose.material3.FilterChip(
        selected = on, onClick = { onChange(!on) }, label = { Text((if (on) "✓ " else "") + label, Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }, modifier = modifier.heightIn(min = 44.dp), shape = CircleShape, border = null,
        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(containerColor = Color(0x26FFFFFF), labelColor = Color(0xFFE6E0FF), selectedContainerColor = Color(0xFFFFC62E), selectedLabelColor = Color(0xFF2A1F00)),
    )
}

/** Opens the share sheet with the card as a picture. Nothing leaves the phone by itself. */
private suspend fun share(context: Context, painter: YearPainter, options: ShareOptions, year: Int) {
    val picture = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
    painter.draw(android.graphics.Canvas(picture), YearScene.SHARE, YearScene.SHARE.poster, 1080f, 1920f, options, picture = true)
    val file = withContext(Dispatchers.IO) {
        File(context.cacheDir, "share").apply { mkdirs() }.resolve("my-$year-in-money.png").also { f -> f.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri(null, uri) }
    runCatching { context.startActivity(Intent.createChooser(send, null)) }
}

/** Seconds a new page takes to cover the old one. */
private const val CHANGE = .6f
