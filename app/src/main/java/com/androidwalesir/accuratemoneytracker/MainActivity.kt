package com.androidwalesir.accuratemoneytracker

import android.content.Intent
import android.os.Bundle
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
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
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.ui.AppRoot
import com.androidwalesir.accuratemoneytracker.ui.AppUiState
import com.androidwalesir.accuratemoneytracker.ui.AppViewModel
import com.androidwalesir.accuratemoneytracker.ui.Formatting
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.formattingLocale
import com.androidwalesir.accuratemoneytracker.ui.theme.AppTheme
import com.androidwalesir.accuratemoneytracker.ui.uiLocale
import dagger.hilt.android.AndroidEntryPoint

// AppCompatActivity (not ComponentActivity) so AppCompatDelegate per-app language works on API 29–32.
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private val viewModel: AppViewModel by viewModels()

    /** Incremented for each "Add expense" launcher-shortcut intent. */
    private val addRequests = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { viewModel.state.value is AppUiState.Loading }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        publishShortcuts()
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val ready = state as? AppUiState.Ready ?: return@setContent
            val adds by addRequests.collectAsStateWithLifecycle()
            AppTheme(mode = ready.prefs.theme, dynamicColor = ready.prefs.dynamicColor) {
                val formatting = Formatting(formattingLocale(uiLocale(), ready.prefs.region))
                CompositionLocalProvider(LocalFormatting provides formatting) {
                    // Exposes testTags as resource ids for UI Automator / accessibility tooling.
                    Box(Modifier.semantics { testTagsAsResourceId = true }) { AppRoot(ready.prefs, adds) }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == ACTION_ADD_EXPENSE) addRequests.value++
    }

    // Dynamic (not static XML) so the target package is right for both the play and foss flavors.
    private fun publishShortcuts() {
        val shortcut = ShortcutInfoCompat.Builder(this, "add_expense")
            .setShortLabel(getString(R.string.shortcut_add_expense))
            .setIcon(IconCompat.createWithResource(this, R.drawable.ic_shortcut_add))
            .setIntent(Intent(this, MainActivity::class.java).setAction(ACTION_ADD_EXPENSE))
            .build()
        ShortcutManagerCompat.setDynamicShortcuts(this, listOf(shortcut))
    }

    companion object {
        const val ACTION_ADD_EXPENSE = "com.androidwalesir.accuratemoneytracker.ADD_EXPENSE"
    }
}
