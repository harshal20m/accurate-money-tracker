package com.androidwalesir.accuratemoneytracker.ui

import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.androidwalesir.accuratemoneytracker.AppActivity
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.data.prefs.SetupItem
import com.androidwalesir.accuratemoneytracker.data.db.AppDatabase
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * First-run flow on a clean install: the required steps with defaults and a chosen look, then the optional checklist.
 * Data is wiped before the activity (and so Hilt's DataStore/Room singletons) is created.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class OnboardingFlowTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val ctx: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun s(id: Int) = ctx.getString(id)
    private fun s(id: Int, vararg args: Any) = ctx.getString(id, *args)

    @Before fun wipe() {
        ctx.deleteDatabase(AppDatabase.NAME)
        File(ctx.filesDir, "datastore").deleteRecursively()
    }

    @Test fun requiredStepsWithDefaultsThenSkipOptionalSteps() {
        ActivityScenario.launch(AppActivity::class.java).use {
            compose.waitUntilAtLeastOneExists(hasText(s(R.string.onboarding_welcome_title)), 10_000)
            compose.onNodeWithTag("onboarding_continue").performClick()          // language & region
            // The look has to be chosen: nothing is ticked and there's no way on before that.
            compose.onNodeWithText(s(R.string.onboarding_look_title)).assertExists()
            compose.onNodeWithTag("onboarding_continue").assertIsNotEnabled()
            compose.onNodeWithTag("design_AURORA").performClick()
            compose.onNodeWithTag("onboarding_continue").assertIsEnabled().performClick()
            compose.onNodeWithText(s(R.string.onboarding_currency_title)).assertExists()
            compose.onNodeWithTag("onboarding_continue").performClick()          // base currency
            compose.onNodeWithText(s(R.string.onboarding_account_title)).assertExists()
            compose.onNodeWithTag("onboarding_use_default").performClick()       // first account: Cash
            compose.onNodeWithTag("onboarding_ai_later").performClick()          // no model download in tests
            compose.waitUntilAtLeastOneExists(hasTestTag("tour_skip"), 15_000)
            compose.onNodeWithTag("tour_skip").performClick()
            compose.waitUntilDoesNotExist(hasTestTag("tour"), 5_000)

            compose.waitUntilAtLeastOneExists(hasText(s(R.string.checklist_title)), 10_000)
            // Skip every optional item; the card disappears.
            // Each skip is an async DataStore write: wait for the progress line ("n of 8 done") before the next click.
            // The card shows only the next two items, so the number of Skip buttons can't be used.
            val skip = hasText(s(R.string.action_skip))
            val total = SetupItem.entries.size
            for (done in 1 until total) {
                compose.onAllNodes(skip)[0].performClick()
                compose.waitUntilAtLeastOneExists(hasText(s(R.string.checklist_progress, done, total)), 5_000)
            }
            compose.onAllNodes(skip)[0].performClick()
            compose.waitUntilDoesNotExist(hasText(s(R.string.checklist_title)), 5_000)

            // The Cash account exists.
            compose.onNodeWithText(s(R.string.nav_accounts)).performClick()
            compose.waitUntilAtLeastOneExists(hasText(s(R.string.account_default_cash)), 5_000)
        }
    }
}
