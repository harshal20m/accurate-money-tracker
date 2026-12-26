package com.androidwalesir.accuratemoneytracker.ui.feature.more

import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import com.androidwalesir.accuratemoneytracker.ui.feature.lending.LendingBadgeViewModel
import com.androidwalesir.accuratemoneytracker.BuildConfig
import com.androidwalesir.accuratemoneytracker.ui.tour.tourTarget
import com.androidwalesir.accuratemoneytracker.ui.tour.TourTarget
import com.androidwalesir.accuratemoneytracker.ui.navigation.LocalNavBarSpace
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ui.components.FeatureTile
import com.androidwalesir.accuratemoneytracker.ui.components.GroupCard
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.HeroCard
import com.androidwalesir.accuratemoneytracker.ui.components.NavRow
import com.androidwalesir.accuratemoneytracker.ui.components.Tone

private data class Tile(val icon: String, val title: Int, val subtitle: Int, val tone: Tone, val tag: String, val badge: Int, val onClick: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreScreen(
    onCategories: () -> Unit,
    onRecurring: () -> Unit,
    onSettings: () -> Unit,
    onProjects: () -> Unit,
    onLending: () -> Unit,
    onHabits: () -> Unit,
    onGoals: () -> Unit,
    onSubscriptions: () -> Unit,
    onReview: () -> Unit,
    onImport: () -> Unit,
    reviewCount: Int,
    /** People with something open, and whether any of it is overdue. */
    lending: LendingBadgeViewModel.Badge = LendingBadgeViewModel.Badge(),
    /** Bills to pay and habits to look after today. */
    bills: Int = 0,
    habits: Int = 0,
) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        topBar = { LargeTopAppBar(title = { Text(stringResource(R.string.nav_more)) }, scrollBehavior = scroll) },
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            if (reviewCount > 0) {
                HeroCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(), Tone.PRIMARY, onClick = onReview) {
                    Text("📥", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        pluralStringResource(R.plurals.review_banner, reviewCount, reviewCount),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(stringResource(R.string.review_more_hint), style = MaterialTheme.typography.bodyMedium)
                }
            }

            val tiles = listOfNotNull(
                if (!BuildConfig.DETECTION) null else Tile("📥", R.string.review_title, R.string.review_more_hint, Tone.PRIMARY, "more_review", reviewCount, onReview),
                Tile("📄", R.string.import_title, R.string.import_more_hint, Tone.SECONDARY, "more_import", 0, onImport),
                Tile("🧳", R.string.projects_title, R.string.projects_more_hint, Tone.TERTIARY, "more_projects", 0, onProjects),
                Tile("🤝", R.string.lending_title, R.string.lending_more_hint, Tone.SECONDARY, "more_lending", lending.people, onLending),
                Tile("🎯", R.string.habits_title, R.string.habits_more_hint, Tone.TERTIARY, "more_habits", habits, onHabits),
                Tile("🐷", R.string.goals_title, R.string.goals_more_hint, Tone.PRIMARY, "more_goals", 0, onGoals),
                Tile("🍿", R.string.subs_title, R.string.subs_more_hint, Tone.SECONDARY, "more_subscriptions", 0, onSubscriptions),
                Tile("🔁", R.string.recurring_title, R.string.recurring_more_hint, Tone.PRIMARY, "more_recurring", bills, onRecurring),
            )
            BoxWithConstraints(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                val columns = when {
                    maxWidth >= 840.dp -> 4
                    maxWidth >= 560.dp -> 3
                    else -> 2
                }
                Column(Modifier.tourTarget(TourTarget.TOOLS), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    tiles.chunked(columns).forEach { row ->
                        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { t ->
                                FeatureTile(
                                    t.icon, stringResource(t.title), t.onClick,
                                    Modifier.weight(1f).fillMaxHeight().testTag(t.tag).then(if (t.tag == "more_review") Modifier.tourTarget(TourTarget.REVIEW) else Modifier),
                                    subtitle = stringResource(t.subtitle), tone = t.tone, badge = t.badge, urgent = t.tag == "more_lending" && lending.overdue,
                                )
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }

            GroupCard {
                NavRow("🏷️", stringResource(R.string.categories_title), onCategories, subtitle = stringResource(R.string.settings_categories_hint))
                GroupDivider()
                NavRow("⚙️", stringResource(R.string.settings_title), onSettings, Modifier.testTag("more_settings").tourTarget(TourTarget.SETTINGS), tone = Tone.NEUTRAL)
            }
            Spacer(Modifier.height(24.dp + LocalNavBarSpace.current))
        }
    }
}
