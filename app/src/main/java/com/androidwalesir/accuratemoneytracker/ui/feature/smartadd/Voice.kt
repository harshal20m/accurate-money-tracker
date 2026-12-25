package com.androidwalesir.accuratemoneytracker.ui.feature.smartadd

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import com.androidwalesir.accuratemoneytracker.R

/**
 * The microphone in Tell AI: the phone's own speech typing hears the words, and they land in the text field for the
 * user to check before sending. The app gets only the text, never the sound (Android's recognizer handles that; on
 * many phones that is Google's, online unless its offline language is installed). Hidden where a phone has none.
 */
@Composable
fun VoiceButton(onHeard: (String) -> Unit) {
    val context = LocalContext.current
    if (!remember { hasSpeech(context) }) return
    val language = LocalConfiguration.current.locales[0].stripExtensions().toLanguageTag()
    val prompt = stringResource(R.string.smart_voice_prompt)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.let(onHeard)
    }
    val label = stringResource(R.string.smart_voice)
    IconButton(
        onClick = {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            try { launcher.launch(intent) } catch (_: ActivityNotFoundException) { }
        },
        modifier = Modifier.testTag("smart_voice").semantics { contentDescription = label },
    ) { Text("🎤", fontSize = 22.sp) }
}

private fun hasSpeech(context: Context) =
    context.packageManager.queryIntentActivities(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0).isNotEmpty()

/** What was heard goes after what's already typed, as one more piece. */
internal fun appendHeard(text: String, heard: String): String =
    if (text.isBlank()) heard else text.trimEnd().trimEnd(',') + ", " + heard
