package com.androidwalesir.accuratemoneytracker.ui.feature.settings

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.tile.QuickTile
import com.androidwalesir.accuratemoneytracker.ui.components.RowIcon
import com.androidwalesir.accuratemoneytracker.ui.components.rowColors
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.SheetFrame

/** Puts the app's buttons into Quick Settings: Android 13 and newer ask the user, on older phones they do it by hand. */
@Composable
fun TilesSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val asks = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    // Some phones never show Android's question, or stop asking after a few times "no".
    var byHand by rememberSaveable { mutableStateOf(!asks) }
    var there by remember { mutableStateOf(QuickTile.entries.filter { it.isThere(context) }) }
    SheetFrame("tiles_sheet", "⚡ " + stringResource(R.string.tiles_title), onDismiss) {
        Text(stringResource(R.string.tiles_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column {
            for (t in QuickTile.entries) {
                ListItem(
                    leadingContent = { RowIcon(t.emoji) },
                    headlineContent = { Text(stringResource(t.label), fontWeight = FontWeight.Medium) },
                    trailingContent = {
                        if (t in there) Text("✓ " + stringResource(R.string.tiles_there), color = MaterialTheme.colorScheme.primary)
                        else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Button({ t.request(context) { if (it) there = there + t else byHand = true } }, Modifier.testTag("tile_put_${t.name}")) { Text(stringResource(R.string.tiles_put)) }
                    },
                    colors = rowColors(),
                )
            }
        }
        if (byHand && there.size < QuickTile.entries.size) Surface(Modifier.fillMaxWidth().testTag("tiles_steps"), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
            Column(Modifier.padding(16.dp)) {
                if (asks) Text(stringResource(R.string.tiles_by_hand), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.tiles_steps), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
