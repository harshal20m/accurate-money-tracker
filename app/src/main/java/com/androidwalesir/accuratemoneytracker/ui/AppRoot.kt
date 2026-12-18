package com.androidwalesir.accuratemoneytracker.ui

import androidx.compose.runtime.Composable
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefs
import com.androidwalesir.accuratemoneytracker.ui.feature.onboarding.OnboardingScreen
import com.androidwalesir.accuratemoneytracker.ui.navigation.MainScaffold

@Composable
fun AppRoot(prefs: UserPrefs, addRequests: Int = 0) {
    if (!prefs.onboardingDone) OnboardingScreen() else MainScaffold(prefs, addRequests)
}
