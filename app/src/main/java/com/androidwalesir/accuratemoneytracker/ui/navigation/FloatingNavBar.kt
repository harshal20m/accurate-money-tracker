package com.androidwalesir.accuratemoneytracker.ui.navigation

import com.androidwalesir.accuratemoneytracker.ui.components.rememberFittingStyle
import com.androidwalesir.accuratemoneytracker.ui.theme.LocalDesign
import com.androidwalesir.accuratemoneytracker.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Room a tab's screen leaves at the bottom (lists and FABs) so the floating bar covers nothing; 0 with a rail. */
val LocalNavBarSpace = compositionLocalOf<Dp> { 0.dp }

val NAV_PILL_HEIGHT = 68.dp
val NAV_PILL_MARGIN = 12.dp

class NavPillItem(val label: String, val icon: Painter, val badge: Int, /** Something new inside, without a number. */ val dot: Boolean = false, val onClick: () -> Unit)

/** The phone's navigation: a pill floating over the content, with a highlight that springs between tabs. */
@Composable
fun FloatingNavBar(items: List<NavPillItem>, selected: Int, modifier: Modifier = Modifier) {
    val design = LocalDesign.current
    Surface(
        shape = CircleShape,
        color = design?.nav ?: MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, design?.line ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.padding(horizontal = 20.dp, vertical = NAV_PILL_MARGIN).widthIn(max = 480.dp).fillMaxWidth().height(NAV_PILL_HEIGHT),
    ) {
        BoxWithConstraints(Modifier.padding(6.dp)) {
            val slot = maxWidth / items.size
            val labels = rememberFittingStyle(items.map { it.label }, MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), slot - 6.dp)
            val x by animateDpAsState(slot * selected.coerceAtLeast(0), spring(0.65f, Spring.StiffnessMediumLow), label = "navHighlight")
            if (selected >= 0) Box(
                Modifier.offset(x = x).width(slot).fillMaxHeight().background(design?.navOn ?: MaterialTheme.colorScheme.secondaryContainer, CircleShape),
            )
            Row(Modifier.selectableGroup()) {
                items.forEachIndexed { i, item ->
                    val on = i == selected
                    val color by animateColorAsState(
                        if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant, label = "navColor",
                    )
                    val scale by animateFloatAsState(if (on) 1.12f else 1f, spring(Spring.DampingRatioHighBouncy, Spring.StiffnessMediumLow), label = "navIcon")
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                            .selectable(on, remember { MutableInteractionSource() }, androidx.compose.material3.ripple(), role = Role.Tab, onClick = item.onClick),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
                            if (item.badge > 0) BadgedBox(badge = { Badge { Text(item.badge.toString()) } }) { Icon(item.icon, null, tint = color) }
                            else if (item.dot) BadgedBox(badge = { Badge(Modifier.testTag("nav_dot")) }) { Icon(item.icon, stringResource(R.string.notice_waiting), tint = color) }
                            else Icon(item.icon, null, tint = color)
                        }
                        Text(
                            item.label, color = color, style = labels, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}
