package com.androidwalesir.accuratemoneytracker.ui.feature.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.androidwalesir.accuratemoneytracker.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreScreen(
    onCategories: () -> Unit,
    onRecurring: () -> Unit,
    onSettings: () -> Unit,
    onProjects: () -> Unit,
    onLending: () -> Unit,
    onHabits: () -> Unit,
    onReview: () -> Unit,
    onImport: () -> Unit,
    reviewCount: Int,
) {
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_more)) }) }) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            ListItem(
                leadingContent = { Text("📥") },
                headlineContent = { Text(stringResource(R.string.review_title)) },
                supportingContent = {
                    Text(
                        if (reviewCount > 0) androidx.compose.ui.res.pluralStringResource(R.plurals.review_banner, reviewCount, reviewCount)
                        else stringResource(R.string.review_more_hint)
                    )
                },
                modifier = Modifier.clickable(onClick = onReview).testTag("more_review"),
            )
            ListItem(
                leadingContent = { Text("📄") },
                headlineContent = { Text(stringResource(R.string.import_title)) },
                supportingContent = { Text(stringResource(R.string.import_more_hint)) },
                modifier = Modifier.clickable(onClick = onImport).testTag("more_import"),
            )
            ListItem(
                leadingContent = { Text("🧳") },
                headlineContent = { Text(stringResource(R.string.projects_title)) },
                supportingContent = { Text(stringResource(R.string.projects_more_hint)) },
                modifier = Modifier.clickable(onClick = onProjects).testTag("more_projects"),
            )
            ListItem(
                leadingContent = { Text("🤝") },
                headlineContent = { Text(stringResource(R.string.lending_title)) },
                supportingContent = { Text(stringResource(R.string.lending_more_hint)) },
                modifier = Modifier.clickable(onClick = onLending).testTag("more_lending"),
            )
            ListItem(
                leadingContent = { Text("🎯") },
                headlineContent = { Text(stringResource(R.string.habits_title)) },
                supportingContent = { Text(stringResource(R.string.habits_more_hint)) },
                modifier = Modifier.clickable(onClick = onHabits).testTag("more_habits"),
            )
            ListItem(
                leadingContent = { Text("🏷️") },
                headlineContent = { Text(stringResource(R.string.categories_title)) },
                modifier = Modifier.clickable(onClick = onCategories),
            )
            ListItem(
                leadingContent = { Text("🔁") },
                headlineContent = { Text(stringResource(R.string.recurring_title)) },
                supportingContent = { Text(stringResource(R.string.recurring_more_hint)) },
                modifier = Modifier.clickable(onClick = onRecurring),
            )
            ListItem(
                leadingContent = { Icon(Icons.Filled.Settings, null) },
                headlineContent = { Text(stringResource(R.string.settings_title)) },
                modifier = Modifier.clickable(onClick = onSettings),
            )
        }
    }
}
