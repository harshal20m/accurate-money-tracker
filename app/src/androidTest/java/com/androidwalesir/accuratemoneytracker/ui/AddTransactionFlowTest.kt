package com.androidwalesir.accuratemoneytracker.ui

import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.androidwalesir.accuratemoneytracker.AppActivity
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.AppDatabase
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/**
 * Fast-entry path: FAB → keypad 2 5 0 → category → Save. That is 2 taps after the amount.
 * Then delete from the edit sheet and undo from the snackbar.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AddTransactionFlowTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val ctx: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun s(id: Int) = ctx.getString(id)

    @Before fun wipe() {
        ctx.deleteDatabase(AppDatabase.NAME)
        File(ctx.filesDir, "datastore").deleteRecursively()
    }

    @Test fun addExpenseInTwoTapsAfterAmount_thenDeleteAndUndo() {
        ActivityScenario.launch(AppActivity::class.java).use {
            // Onboarding with defaults.
            compose.waitUntilAtLeastOneExists(hasText(s(R.string.onboarding_welcome_title)), 10_000)
            compose.onNodeWithTag("onboarding_continue").performClick()
            compose.onNodeWithTag("design_NONE").performClick()
            compose.onNodeWithTag("onboarding_continue").performClick()
            compose.onNodeWithTag("onboarding_continue").performClick()
            compose.onNodeWithTag("onboarding_use_default").performClick()
            compose.onNodeWithTag("onboarding_ai_later").performClick()          // no model download in tests
            compose.waitUntilAtLeastOneExists(hasTestTag("tour_skip"), 15_000)
            compose.onNodeWithTag("tour_skip").performClick()
            compose.waitUntilDoesNotExist(hasTestTag("tour"), 5_000)
            compose.waitUntilAtLeastOneExists(hasTestTag("fab_add"), 10_000)

            // Tapping the back arrow several times quickly must not leave an empty screen.
            compose.onNodeWithContentDescription(s(R.string.settings_title)).performClick()
            compose.waitUntilAtLeastOneExists(hasContentDescription(s(R.string.action_back)), 5_000)
            val goBack = compose.onNode(hasContentDescription(s(R.string.action_back)) and hasClickAction() or (hasClickAction() and hasAnyDescendant(hasContentDescription(s(R.string.action_back)))))
                .fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
            compose.runOnUiThread { repeat(3) { goBack() } }
            compose.waitUntilAtLeastOneExists(hasTestTag("fab_add"), 5_000)

            compose.onNodeWithTag("fab_add").performClick()
            compose.waitUntilAtLeastOneExists(hasTestTag("key_2"), 5_000)
            compose.onNodeWithTag("key_2").performClick()
            compose.onNodeWithTag("key_5").performClick()
            compose.onNodeWithTag("key_0").performClick()

            var taps = 0
            compose.onAllNodesWithTag("category_chip")[0].performClick(); taps++
            compose.onNodeWithTag("save_tx").performClick(); taps++
            assert(taps <= 3)

            // Today's cell shows the compact amount.
            val today = "day_${DayKey.of(LocalDate.now())}"
            compose.waitUntilAtLeastOneExists(hasTestTag(today) and hasText("250", substring = true), 5_000)

            // Open the day, edit the row, delete it, then undo from the toast.
            // Semantic click: after scrolling, the cell can sit under the floating Add button.
            compose.onNodeWithTag(today).performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
            compose.waitUntilAtLeastOneExists(hasTestTag("tx_row"), 5_000)
            compose.onNodeWithTag("tx_row").performClick()
            compose.waitUntilAtLeastOneExists(hasTestTag("save_tx"), 5_000)
            // The toast hides itself after a few seconds and the test clock skips through animations,
            // so step it frame by frame until Undo is tapped.
            val todayWithAmount = hasTestTag(today) and hasText("250", substring = true)
            fun stepUntil(done: () -> Boolean) = compose.waitUntil(10_000) { compose.mainClock.advanceTimeByFrame(); done() }
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            compose.onNodeWithContentDescription(s(R.string.action_delete)).performClick()
            stepUntil { compose.onAllNodesWithTag("toast_undo").fetchSemanticsNodes().isNotEmpty() }
            stepUntil { compose.onAllNodes(todayWithAmount).fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithTag("toast_undo").performSemanticsAction(SemanticsActions.OnClick)
            compose.mainClock.autoAdvance = true
            compose.waitUntilAtLeastOneExists(hasTestTag(today) and hasText("250", substring = true), 5_000)
        }
    }
}
