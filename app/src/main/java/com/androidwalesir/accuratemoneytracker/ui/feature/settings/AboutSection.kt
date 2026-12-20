package com.androidwalesir.accuratemoneytracker.ui.feature.settings

import androidx.compose.ui.res.stringArrayResource
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.annotation.ArrayRes
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.androidwalesir.accuratemoneytracker.BuildConfig
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ui.components.GroupCard
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.NavRow
import com.androidwalesir.accuratemoneytracker.ui.components.RowIcon

/** Who made the app, where to find them, and which version this is. */
@Composable
fun AboutSection() {
    val context = LocalContext.current
    var page by rememberSaveable { mutableStateOf<AboutPage?>(null) }
    page?.let { AboutDialog(it) { page = null } }
    GroupCard(title = stringResource(R.string.about_title)) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp).testTag("about_author"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            RowIcon("👨‍💻")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.about_made_by), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.about_author), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
        }
        GroupDivider()
        NavRow("🐙", stringResource(R.string.about_github), { context.open(R.string.about_github_url) }, Modifier.testTag("about_github"), subtitle = stringResource(R.string.about_github_name))
        GroupDivider()
        NavRow("📸", stringResource(R.string.about_instagram), { context.open(R.string.about_instagram_url) }, Modifier.testTag("about_instagram"), subtitle = stringResource(R.string.about_instagram_name))
        GroupDivider()
        NavRow("🔒", stringResource(R.string.about_privacy), { page = AboutPage.PRIVACY }, Modifier.testTag("about_privacy"), subtitle = stringResource(R.string.about_privacy_hint))
        GroupDivider()
        NavRow("⚖️", stringResource(R.string.about_licence), { page = AboutPage.LICENCE }, Modifier.testTag("about_licence"), subtitle = stringResource(R.string.about_licence_hint))
        GroupDivider()
        Text(
            stringResource(R.string.about_version, BuildConfig.VERSION_NAME), Modifier.padding(16.dp).testTag("about_version"),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private enum class AboutPage(@param:StringRes val title: Int, @param:ArrayRes val text: Int) {
    PRIVACY(R.string.about_privacy, R.array.privacy_text), LICENCE(R.string.about_licence, R.array.licence_text),
}

@Composable
private fun AboutDialog(page: AboutPage, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(page.title)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()).testTag("about_text"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            stringArrayResource(page.text).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) } },
)

/** Opens the page in the matching app or the browser; without either, nothing happens. */
private fun Context.open(@StringRes url: Int) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, getString(url).toUri())) }
}
