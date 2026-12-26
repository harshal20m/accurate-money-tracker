package com.androidwalesir.accuratemoneytracker

import com.androidwalesir.accuratemoneytracker.ui.StartPicture
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign
import androidx.core.view.WindowCompat
import com.androidwalesir.accuratemoneytracker.ui.inTextLocale
import com.androidwalesir.accuratemoneytracker.ui.theme.isAppInDarkTheme
import com.androidwalesir.accuratemoneytracker.ui.theme.Wallpaper
import com.androidwalesir.accuratemoneytracker.ui.theme.Designs
import android.content.Intent
import android.os.Bundle
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import android.view.WindowManager
import com.androidwalesir.accuratemoneytracker.ui.AppLock
import com.androidwalesir.accuratemoneytracker.ui.LockScreen
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.ui.AppRoot
import com.androidwalesir.accuratemoneytracker.ui.AppUiState
import com.androidwalesir.accuratemoneytracker.ui.AppViewModel
import com.androidwalesir.accuratemoneytracker.ui.Formatting
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.LocalToday
import com.androidwalesir.accuratemoneytracker.ui.components.rememberToday
import com.androidwalesir.accuratemoneytracker.ui.formattingLocale
import com.androidwalesir.accuratemoneytracker.ui.theme.AppTheme
import com.androidwalesir.accuratemoneytracker.ui.uiLocale
import dagger.hilt.android.AndroidEntryPoint

/** A shortcut or notification tap for the UI to act on once. */
data class LaunchEvent(val seq: Int, val action: String, val ruleId: Long = 0, val date: Int = 0, val detectionId: Long = 0, val categoryId: Long = 0, val accountId: Long = 0)

// AppCompatActivity (not ComponentActivity) so AppCompatDelegate per-app language works on API 29–32.
@AndroidEntryPoint
class AppActivity : AppCompatActivity() {

    private val viewModel: AppViewModel by viewModels()
    @javax.inject.Inject lateinit var scheduler: com.androidwalesir.accuratemoneytracker.work.WorkScheduler

    /** The latest shortcut/notification intent to act on; [LaunchEvent.seq] makes repeats distinct. */
    private val launchEvents = MutableStateFlow<LaunchEvent?>(null)

    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(newBase.inTextLocale())

    override fun onCreate(savedInstanceState: Bundle?) {
        StartPicture.reset()
        installSplashScreen().setKeepOnScreenCondition { viewModel.state.value is AppUiState.Loading || StartPicture.stays() }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        AppIcons.publishShortcuts(this)
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val ready = state as? AppUiState.Ready ?: return@setContent
            val launch by launchEvents.collectAsStateWithLifecycle()
            val locked by AppLock.locked.collectAsStateWithLifecycle()
            val today = rememberToday()
            LaunchedEffect(today) { scheduler.onAppOpened(today) }
            val secure = ready.prefs.secureScreen
            LaunchedEffect(secure) {
                // Blocks screenshots/screen recording and blanks the app in Recents.
                if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            // The app's own look decides about the clock and battery on top, not the phone's.
            val dark = Designs.colors(ready.prefs.design)?.dark ?: isAppInDarkTheme(ready.prefs.theme)
            LaunchedEffect(dark, ready.prefs.design) {
                // Otherwise the system lays a white or grey strip over the wallpaper behind its three buttons.
                window.isNavigationBarContrastEnforced = ready.prefs.design == AppDesign.NONE
                WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
            }
            AppTheme(mode = ready.prefs.theme, dynamicColor = ready.prefs.dynamicColor, design = ready.prefs.design) {
                val formatting = Formatting(formattingLocale(uiLocale(), ready.prefs.region), ready.prefs.hideAmounts)
                CompositionLocalProvider(LocalFormatting provides formatting, LocalToday provides today) {
                    // Exposes testTags as resource ids for UI Automator / accessibility tooling.
                    Box(Modifier.semantics { testTagsAsResourceId = true }) {
                        if (ready.prefs.appLock && locked) { Wallpaper(ready.prefs.design, calm = true); LockScreen() } else AppRoot(ready.prefs, launch)
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AppLock.onStart()
        AppIcons.cancel()
    }

    override fun onStop() {
        super.onStop()
        // A rotation isn't "leaving the app".
        if (isChangingConfigurations) return
        AppLock.onStop()
        val p = (viewModel.state.value as? AppUiState.Ready)?.prefs ?: return
        val currency = p.baseCurrency?.code ?: return
        AppIcons.changeSoon(this, p.design, currency) { scheduler.refreshWidgets() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in HANDLED) return
        val seq = (launchEvents.value?.seq ?: 0) + 1
        launchEvents.value = LaunchEvent(
            seq, action, intent.getLongExtra(EXTRA_RULE_ID, 0), intent.getIntExtra(EXTRA_DATE, 0), intent.getLongExtra(EXTRA_DETECTION_ID, 0),
            intent.getLongExtra(EXTRA_CATEGORY_ID, 0), intent.getLongExtra(EXTRA_ACCOUNT_ID, 0),
        )
    }

    companion object {
        /** The add sheet with the type used last (the widgets). */
        const val ACTION_ADD = "com.androidwalesir.accuratemoneytracker.ADD"
        const val ACTION_ADD_EXPENSE = "com.androidwalesir.accuratemoneytracker.ADD_EXPENSE"
        const val ACTION_TELL_AI = "com.androidwalesir.accuratemoneytracker.TELL_AI"
        const val ACTION_ADD_FROM_RULE = "com.androidwalesir.accuratemoneytracker.ADD_FROM_RULE"
        const val ACTION_OPEN_BUDGETS = "com.androidwalesir.accuratemoneytracker.OPEN_BUDGETS"
        const val ACTION_OPEN_REPORTS = "com.androidwalesir.accuratemoneytracker.OPEN_REPORTS"
        const val ACTION_OPEN_LENDING = "com.androidwalesir.accuratemoneytracker.OPEN_LENDING"
        const val ACTION_OPEN_HABITS = "com.androidwalesir.accuratemoneytracker.OPEN_HABITS"
        const val ACTION_OPEN_REVIEW = "com.androidwalesir.accuratemoneytracker.OPEN_REVIEW"
        const val ACTION_REVIEW_DETECTION = "com.androidwalesir.accuratemoneytracker.REVIEW_DETECTION"
        const val ACTION_OPEN_UPDATE = "com.androidwalesir.accuratemoneytracker.OPEN_UPDATE"
        const val ACTION_OPEN_GOALS = "com.androidwalesir.accuratemoneytracker.OPEN_GOALS"
        const val ACTION_OPEN_RECURRING = "com.androidwalesir.accuratemoneytracker.OPEN_RECURRING"
        const val ACTION_PAY_CARD = "com.androidwalesir.accuratemoneytracker.PAY_CARD"
        const val EXTRA_ACCOUNT_ID = "account_id"
        const val EXTRA_RULE_ID = "rule_id"
        const val EXTRA_CATEGORY_ID = "category_id"
        const val EXTRA_DETECTION_ID = "detection_id"
        const val EXTRA_DATE = "date"
        private val HANDLED = setOf(
            ACTION_TELL_AI, ACTION_ADD, ACTION_ADD_EXPENSE, ACTION_ADD_FROM_RULE, ACTION_OPEN_BUDGETS, ACTION_OPEN_REPORTS, ACTION_OPEN_LENDING, ACTION_OPEN_HABITS,
            ACTION_OPEN_REVIEW, ACTION_REVIEW_DETECTION, ACTION_OPEN_UPDATE, ACTION_OPEN_GOALS, ACTION_OPEN_RECURRING, ACTION_PAY_CARD,
        )
    }
}
