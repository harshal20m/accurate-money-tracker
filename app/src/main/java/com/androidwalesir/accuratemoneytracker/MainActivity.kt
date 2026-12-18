package com.androidwalesir.accuratemoneytracker

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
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

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { viewModel.state.value is AppUiState.Loading }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val ready = state as? AppUiState.Ready ?: return@setContent
            AppTheme(mode = ready.prefs.theme, dynamicColor = ready.prefs.dynamicColor) {
                val formatting = Formatting(formattingLocale(uiLocale(), ready.prefs.region))
                CompositionLocalProvider(LocalFormatting provides formatting) {
                    AppRoot(ready.prefs)
                }
            }
        }
    }
}
