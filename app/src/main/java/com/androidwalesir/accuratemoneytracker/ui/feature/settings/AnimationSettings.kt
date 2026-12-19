package com.androidwalesir.accuratemoneytracker.ui.feature.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.data.prefs.AnimationSpeed
import com.androidwalesir.accuratemoneytracker.data.prefs.ScreenAnimation
import com.androidwalesir.accuratemoneytracker.ui.components.GroupCard
import com.androidwalesir.accuratemoneytracker.ui.components.GroupLabel
import com.androidwalesir.accuratemoneytracker.ui.components.GroupNote
import com.androidwalesir.accuratemoneytracker.ui.components.LocalToasts
import com.androidwalesir.accuratemoneytracker.ui.components.SwitchRow
import com.androidwalesir.accuratemoneytracker.ui.components.Tone
import com.androidwalesir.accuratemoneytracker.ui.navigation.ScreenTransitions
import kotlinx.coroutines.delay

fun ScreenAnimation.labelRes() = when (this) {
    ScreenAnimation.SLIDE -> R.string.anim_slide
    ScreenAnimation.FADE -> R.string.anim_fade
    ScreenAnimation.ZOOM -> R.string.anim_zoom
    ScreenAnimation.RISE -> R.string.anim_rise
    ScreenAnimation.BOUNCE -> R.string.anim_bounce
    ScreenAnimation.NONE -> R.string.anim_none
}

/** Pick how screens change (with live previews), how fast, and whether save/delete messages animate. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimationSettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val p by vm.state.collectAsStateWithLifecycle()
    val toasts = LocalToasts.current
    // One clock for all previews, so they move together.
    var second by remember { mutableStateOf(false) }
    LaunchedEffect(p.animationSpeed) { while (true) { delay(1_700); second = !second } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.anim_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            GroupLabel(stringResource(R.string.anim_screens))
            BoxWithConstraints(Modifier.padding(horizontal = 16.dp)) {
                val columns = if (maxWidth >= 560.dp) 3 else 2
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ScreenAnimation.entries.chunked(columns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { style ->
                                StyleCard(style, p.animationSpeed, second, p.screenAnimation == style, Modifier.weight(1f)) { vm.setScreenAnimation(style) }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }

            GroupLabel(stringResource(R.string.anim_speed))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                AnimationSpeed.entries.forEachIndexed { i, speed ->
                    SegmentedButton(
                        selected = p.animationSpeed == speed, onClick = { vm.setAnimationSpeed(speed) },
                        shape = SegmentedButtonDefaults.itemShape(i, AnimationSpeed.entries.size),
                        modifier = Modifier.testTag("anim_speed_${speed.name}"),
                    ) {
                        Text(stringResource(when (speed) {
                            AnimationSpeed.RELAXED -> R.string.anim_speed_relaxed
                            AnimationSpeed.NORMAL -> R.string.anim_speed_normal
                            AnimationSpeed.FAST -> R.string.anim_speed_fast
                        }))
                    }
                }
            }

            GroupCard(title = stringResource(R.string.anim_messages)) {
                SwitchRow(
                    "🎉", stringResource(R.string.anim_toasts), p.toastAnimations, vm::setToastAnimations, Modifier.testTag("anim_toasts"),
                    subtitle = stringResource(R.string.anim_toasts_hint), tone = Tone.TERTIARY,
                )
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { toasts.saved(R.string.anim_sample_saved) }, modifier = Modifier.testTag("anim_try_saved")) { Text(stringResource(R.string.anim_try_saved)) }
                    FilledTonalButton(onClick = { toasts.deleted(R.string.anim_sample_deleted) }, modifier = Modifier.testTag("anim_try_deleted")) { Text(stringResource(R.string.anim_try_deleted)) }
                }
            }
            GroupNote(stringResource(R.string.anim_system_note))
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StyleCard(style: ScreenAnimation, speed: AnimationSpeed, second: Boolean, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val t = remember(style, speed, rtl) { ScreenTransitions(style, speed, rtl) }
    Surface(
        selected = selected, onClick = onClick, shape = RoundedCornerShape(28.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier.semantics { role = Role.RadioButton }.testTag("anim_${style.name}"),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest).clearAndSetSemantics { },
            ) {
                AnimatedContent(
                    second, transitionSpec = { ContentTransform(t.enter(targetState), t.exit(targetState), sizeTransform = null) }, label = "preview",
                ) { MiniScreen(it) }
            }
            Text(
                (if (selected) "✓ " else "") + stringResource(style.labelRes()), style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

/** A tiny stand-in for a screen: a title bar and a few rows. */
@Composable
private fun MiniScreen(second: Boolean) {
    val bg = if (second) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer
    val fg = if (second) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxSize().background(bg).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth(0.5f).height(10.dp).background(fg, RoundedCornerShape(5.dp)))
        (if (second) listOf(1f, 0.8f) else listOf(0.9f, 1f, 0.7f)).forEach {
            Box(Modifier.fillMaxWidth(it).height(if (second) 18.dp else 9.dp).background(fg.copy(alpha = 0.3f), RoundedCornerShape(5.dp)))
        }
    }
}
