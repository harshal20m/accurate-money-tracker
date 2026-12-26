package com.androidwalesir.accuratemoneytracker.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ui.theme.solidSurface
import com.androidwalesir.accuratemoneytracker.ui.theme.LocalDesign
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Expressive building blocks shared by the screens: rounded group cards with inset separators,
 * tonal icon badges, rows with chevrons or switches, and a springy press effect.
 */

/** Colour family for an icon badge or a tile. */
enum class Tone { PRIMARY, SECONDARY, TERTIARY, ERROR, NEUTRAL }

@Composable
fun Tone.container(): Color = when (this) {
    Tone.PRIMARY -> MaterialTheme.colorScheme.primaryContainer
    Tone.SECONDARY -> MaterialTheme.colorScheme.secondaryContainer
    Tone.TERTIARY -> MaterialTheme.colorScheme.tertiaryContainer
    Tone.ERROR -> MaterialTheme.colorScheme.errorContainer
    Tone.NEUTRAL -> MaterialTheme.colorScheme.surfaceContainerHighest
}

@Composable
fun Tone.onContainer(): Color = when (this) {
    Tone.PRIMARY -> MaterialTheme.colorScheme.onPrimaryContainer
    Tone.SECONDARY -> MaterialTheme.colorScheme.onSecondaryContainer
    Tone.TERTIARY -> MaterialTheme.colorScheme.onTertiaryContainer
    Tone.ERROR -> MaterialTheme.colorScheme.onErrorContainer
    Tone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** Shrinks a little while pressed and springs back: tactile feedback for cards and tiles. */
@Composable
fun Modifier.pressScale(source: MutableInteractionSource, pressed: Float = 0.96f): Modifier {
    val isPressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (isPressed) pressed else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "pressScale",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** A small label above a group card. */
@Composable
fun GroupLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 8.dp),
    )
}

/**
 * A rounded card that groups related rows; put [GroupDivider] between rows. Rows should use
 * [rowColors] (transparent) so the card's colour shows through.
 */
@Composable
fun GroupCard(modifier: Modifier = Modifier, title: String? = null, /** 0 in a sheet, which has its own margin. */ edge: androidx.compose.ui.unit.Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) GroupLabel(title)
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow, border = LocalDesign.current?.let { BorderStroke(1.dp, it.line) },
            modifier = Modifier.padding(horizontal = edge).fillMaxWidth(),
        ) {
            Column(Modifier.padding(vertical = 6.dp), content = content)
        }
    }
}

/** An inset separator inside a [GroupCard]: starts after the icon column and fades at both ends. */
@Composable
fun GroupDivider(inset: Boolean = true) {
    val line = MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier
            .padding(start = if (inset) 72.dp else 20.dp, end = 20.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(Brush.horizontalGradient(listOf(line.copy(alpha = 0.9f), line.copy(alpha = 0.9f), line.copy(alpha = 0f)))),
    )
}

/** A separator with a label in the middle, for breaking up long lists. */
@Composable
fun LabeledDivider(text: String, modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.outlineVariant
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(line.copy(alpha = 0f), line))))
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.padding(horizontal = 10.dp)) {
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(line, line.copy(alpha = 0f)))))
    }
}

/** An emoji in a tonal rounded square: the leading icon of rows and tiles. */
@Composable
fun RowIcon(emoji: String, tone: Tone = Tone.SECONDARY, size: Int = 40) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.32f).dp)).background(tone.container()),
        contentAlignment = Alignment.Center,
    ) {
        Text(emoji, style = if (size >= 48) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium)
    }
}

/** Transparent list item colours, for rows inside a [GroupCard]. */
@Composable
fun rowColors() = ListItemDefaults.colors(containerColor = Color.Transparent)

/** Around rows in search results: the [words] searched for are marked, and [above] says where the row belongs. */
class RowSearch(val words: List<String>, val above: String)
val LocalRowSearch = staticCompositionLocalOf<RowSearch?> { null }

/** [text] with the words searched for marked. */
@Composable
fun marked(text: String): AnnotatedString {
    val search = LocalRowSearch.current ?: return AnnotatedString(text)
    val style = SpanStyle(background = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
    return buildAnnotatedString {
        append(text)
        for (w in search.words) {
            var at = text.indexOf(w, ignoreCase = true)
            while (at >= 0) {
                if (at == 0 || !text[at - 1].isLetterOrDigit() || w.length >= 4) addStyle(style, at, at + w.length)
                at = text.indexOf(w, at + w.length, ignoreCase = true)
            }
        }
    }
}

@Composable
private fun rowAbove(): (@Composable () -> Unit)? = LocalRowSearch.current?.let { { Text(it.above, color = MaterialTheme.colorScheme.primary) } }

/** A row that opens something: icon, title, optional subtitle, badge and a chevron. */
@Composable
fun NavRow(
    icon: String,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    tone: Tone = Tone.SECONDARY,
    badge: Int = 0,
    enabled: Boolean = true,
) {
    ListItem(
        leadingContent = { RowIcon(icon, tone) },
        overlineContent = rowAbove(),
        headlineContent = { Text(marked(title), fontWeight = FontWeight.Medium) },
        supportingContent = subtitle?.takeIf { it.isNotEmpty() }?.let { { Text(marked(it), maxLines = 3, overflow = TextOverflow.Ellipsis) } },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (badge > 0) {
                    Badge(containerColor = MaterialTheme.colorScheme.primary) { Text(badge.toString()) }
                    Spacer(Modifier.width(8.dp))
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        colors = rowColors(),
        modifier = modifier.heightIn(min = 64.dp).clickable(enabled = enabled, onClick = onClick),
    )
}

/** A row with a switch; the whole row toggles. */
@Composable
fun SwitchRow(
    icon: String,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    tone: Tone = Tone.SECONDARY,
    enabled: Boolean = true,
) {
    ListItem(
        leadingContent = { RowIcon(icon, tone) },
        overlineContent = rowAbove(),
        headlineContent = { Text(marked(title), fontWeight = FontWeight.Medium) },
        supportingContent = subtitle?.let { { Text(marked(it)) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
        colors = rowColors(),
        modifier = modifier.heightIn(min = 64.dp).toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
    )
}

/** A short note under a group, in muted text. */
@Composable
fun GroupNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 28.dp, vertical = 6.dp),
    )
}

/** A note under a group that says the most important in one line; the rest comes with a tap. */
@Composable
fun MoreNote(short: String, full: String, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(modifier.animateContentSize()) {
        Text(if (open) full else short, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!open) Box(Modifier.heightIn(min = 40.dp).clip(CircleShape).clickable { open = true }, contentAlignment = Alignment.CenterStart) {
            Text(stringResource(R.string.set_more), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** A square-ish feature tile with an icon, title, subtitle and optional count; bounces on press. */
@Composable
fun FeatureTile(
    icon: String,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    tone: Tone = Tone.SECONDARY,
    badge: Int = 0,
    /** The badge is red: something is late. */
    urgent: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        // On a wallpaper a half-clear tile would be hard to read.
        color = LocalDesign.current?.let { lerp(it.solidCard, tone.container(), 0.55f).copy(alpha = 0.92f) } ?: tone.container().copy(alpha = 0.55f),
        interactionSource = source,
        modifier = modifier.pressScale(source),
    ) {
        Column(Modifier.padding(16.dp).heightIn(min = 112.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                RowIcon(icon, tone, size = 44)
                Spacer(Modifier.weight(1f))
                if (badge > 0) Badge(containerColor = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) { Text(badge.toString()) }
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = tone.onContainer())
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A coloured hero card for a screen's headline number or message. */
@Composable
fun HeroCard(modifier: Modifier = Modifier, tone: Tone = Tone.PRIMARY, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    val brush = Brush.linearGradient(listOf(tone.container(), if (LocalDesign.current == null) tone.container().copy(alpha = 0.6f) else lerp(tone.container(), solidSurface(), 0.35f)))
    val shape = RoundedCornerShape(32.dp)
    val inner: @Composable () -> Unit = {
        Column(Modifier.background(brush).padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
    if (onClick != null) {
        Surface(onClick = onClick, shape = shape, color = Color.Transparent, contentColor = tone.onContainer(), interactionSource = source, modifier = modifier.pressScale(source, 0.98f)) { inner() }
    } else {
        Surface(shape = shape, color = Color.Transparent, contentColor = tone.onContainer(), modifier = modifier) { inner() }
    }
}

/** A pill showing a status, e.g. "Ready" or "Off". */
@Composable
fun StatusPill(text: String, tone: Tone, modifier: Modifier = Modifier) {
    Surface(shape = CircleShape, color = tone.container(), modifier = modifier) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = tone.onContainer(),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** The app's standard card: big rounded corners and a soft tonal surface (drop-in for Material's Card). */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    colors: androidx.compose.material3.CardColors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    content: @Composable ColumnScope.() -> Unit,
) {
    androidx.compose.material3.Card(modifier, shape = RoundedCornerShape(28.dp), colors = colors, content = content)
}

/** A tappable [AppCard] that springs a little when pressed. */
@Composable
fun AppCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: androidx.compose.material3.CardColors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    content: @Composable ColumnScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    androidx.compose.material3.Card(
        onClick, modifier.pressScale(source, 0.98f), enabled = enabled, shape = RoundedCornerShape(28.dp), colors = colors,
        interactionSource = source, content = content,
    )
}

/** The floating "+ Add …" button of a screen. Material hides [label] from screen readers and reads the icon's description, so that has to say it. */
@Composable
fun AddButton(
    label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer, contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) = ExtendedFloatingActionButton(
    onClick = onClick, icon = { Icon(Icons.Filled.Add, label) }, text = { Text(label) }, modifier = modifier,
    containerColor = containerColor, contentColor = contentColor,
)

/** What a list says while there is nothing in it: a large emoji, one or two sentences and, where it helps, a button. */
@Composable
fun EmptyState(emoji: String, text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(emoji, fontSize = 56.sp)
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        action?.invoke()
    }
}

/** A small green dot with a ring, at the corner of an icon: something new is waiting there. */
@Composable
fun LiveDot(modifier: Modifier = Modifier) {
    Box(
        modifier.offset(x = 3.dp, y = (-3).dp).size(13.dp).background(solidSurface(), CircleShape).padding(2.dp)
            .background(Color(0xFF25D366), CircleShape),
    )
}
