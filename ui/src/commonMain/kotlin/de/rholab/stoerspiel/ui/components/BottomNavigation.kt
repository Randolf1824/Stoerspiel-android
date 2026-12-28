// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.VerticalDivider
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.icons.LibraryIcon
import de.rholab.stoerspiel.ui.icons.LogIcon
import de.rholab.stoerspiel.ui.icons.SettingsIcon
import de.rholab.stoerspiel.ui.icons.TodayIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.StoerspielMotion
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource

/** The places the bottom navigation leads to (SPEC 10 O3), from left to right. */
enum class MainTab { TODAY, LIBRARY, LOG, SETTINGS }

/** Test tag of the marker below the active tab. */
const val NAV_MARKER_TAG = "nav-marker"

/** As long as the pages slide (design-projekt.md, Bewegung), so that the marker arrives with the page. */
const val NAV_MARKER_MILLIS = 250

/**
 * Navigation of the design system: 80 dp, hairline above, no elevation. Icon, label and below it a 16 × 3 dp marker
 * in `accent`. The marker slides to the tapped tab while the pages slide; colour and weight change in 150 ms.
 */
@Composable
fun BottomNavigation(selected: MainTab, onSelect: (MainTab) -> Unit, modifier: Modifier = Modifier) {
    val colors = StoerspielTheme.colors
    Column(modifier.fillMaxWidth().background(colors.bg)) {
        HorizontalDivider(color = colors.rule)
        BoxWithConstraints(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)) {
            val tabWidth = maxWidth / MainTab.entries.size
            // Measured below the label, which grows with the font size.
            var markerTop by remember { mutableStateOf(0.dp) }
            val density = LocalDensity.current
            val labels = MainTab.entries.map { it.label() }
            val labelSize = commonLabelSize(labels, tabWidth - LABEL_MARGIN * 2)
            val markerX by animateDpAsState(
                targetValue = tabWidth * selected.ordinal + (tabWidth - MARKER_WIDTH) / 2,
                animationSpec = tween(NAV_MARKER_MILLIS, easing = LinearOutSlowInEasing),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (tab in MainTab.entries) {
                    Tab(tab, labels[tab.ordinal], labelSize, tab == selected, { onSelect(tab) }, Modifier.weight(1f)) {
                        markerTop = with(density) { it.toDp() }
                    }
                }
            }
            Box(
                Modifier.align(Alignment.TopStart)
                    .offset(x = markerX, y = markerTop)
                    .size(MARKER_WIDTH, MARKER_HEIGHT)
                    .background(colors.accent)
                    .testTag(NAV_MARKER_TAG),
            )
        }
    }
}

/** The same navigation down the left edge of a wide window (SPEC 6.11). */
@Composable
fun NavigationRail(selected: MainTab, onSelect: (MainTab) -> Unit, modifier: Modifier = Modifier) {
    val colors = StoerspielTheme.colors
    Row(modifier.fillMaxHeight().background(colors.bg)) {
        Column(
            Modifier.windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
            ).width(RAIL_WIDTH).verticalScroll(rememberScrollState()),
        ) {
            val labels = MainTab.entries.map { it.label() }
            val labelSize = commonLabelSize(labels, RAIL_WIDTH - LABEL_MARGIN * 2)
            for (tab in MainTab.entries) {
                Tab(tab, labels[tab.ordinal], labelSize, tab == selected, { onSelect(tab) }, Modifier, marked = true)
            }
        }
        VerticalDivider(color = colors.rule)
    }
}

@Composable
private fun MainTab.label() = stringResource(
    when (this) {
        MainTab.TODAY -> Res.string.nav_today
        MainTab.LIBRARY -> Res.string.nav_library
        MainTab.LOG -> Res.string.nav_log
        MainTab.SETTINGS -> Res.string.nav_settings
    },
)

/** With large type "Einstellungen" would be cut off. All labels get smaller together, until the widest fits [room]. */
@Composable
private fun commonLabelSize(labels: List<String>, room: Dp): TextUnit {
    val style = StoerspielTheme.typography.nav
    val measurer = rememberTextMeasurer()
    val selected = style.copy(fontWeight = SELECTED_WEIGHT)
    val widest = labels.maxOf { measurer.measure(it, selected, maxLines = 1).size.width }
    val available = with(LocalDensity.current) { room.toPx() }
    return if (widest > available) style.fontSize * (available / widest) else style.fontSize
}

@Composable
private fun Tab(
    tab: MainTab,
    label: String,
    labelSize: TextUnit,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    marked: Boolean = false,
    onMarkerTop: (Float) -> Unit = {},
) {
    val colors = StoerspielTheme.colors
    val icon = when (tab) {
        MainTab.TODAY -> TodayIcon
        MainTab.LIBRARY -> LibraryIcon
        MainTab.LOG -> LogIcon
        MainTab.SETTINGS -> SettingsIcon
    }
    val tint by animateColorAsState(
        if (selected) colors.ink else colors.mute,
        StoerspielMotion.select(),
    )
    val source = remember { MutableInteractionSource() }
    // The whole cell is the touch target; the press layer is a rounded area inside it (design-projekt.md).
    Box(modifier.selectable(selected, source, indication = null, role = Role.Tab, onClick = onClick)) {
        Box(
            Modifier.matchParentSize()
                .padding(horizontal = PRESS_INSET_HORIZONTAL, vertical = PRESS_INSET_VERTICAL)
                .clip(StoerspielTheme.shape)
                .indication(source, LocalIndication.current),
        )
        TabContent(icon, label, labelSize, tint, selected, marked, onMarkerTop)
    }
}

@Composable
private fun TabContent(
    icon: ImageVector,
    label: String,
    labelSize: TextUnit,
    tint: Color,
    selected: Boolean,
    marked: Boolean,
    onMarkerTop: (Float) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = BOTTOM_BAR_HEIGHT),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(ICON_TOP))
        Icon(icon, contentDescription = null, Modifier.size(ICON_SIZE), tint = tint)
        Spacer(Modifier.height(GAP))
        Text(
            label,
            color = tint,
            style = StoerspielTheme.typography.nav,
            fontSize = labelSize,
            fontWeight = if (selected) SELECTED_WEIGHT else null,
            maxLines = 1,
        )
        // Room for the marker, which is drawn once above all tabs and slides.
        Spacer(Modifier.height(GAP))
        Spacer(
            Modifier.size(MARKER_WIDTH, MARKER_HEIGHT)
                .background(if (marked && selected) StoerspielTheme.colors.accent else Color.Transparent)
                .onGloballyPositioned { onMarkerTop(it.positionInParent().y) },
        )
        Spacer(Modifier.height(ICON_TOP))
    }
}

private val RAIL_WIDTH = 96.dp
private val SELECTED_WEIGHT = FontWeight(600)
private val LABEL_MARGIN = 3.dp
/** The height of the navigation and of the button bar of a page, above which a message is shown. */
val BOTTOM_BAR_HEIGHT = 80.dp
private val ICON_SIZE = 22.dp
private val GAP = 5.dp
private val ICON_TOP = 15.dp
private val MARKER_WIDTH = 16.dp
private val MARKER_HEIGHT = 3.dp
private val PRESS_INSET_HORIZONTAL = 8.dp
private val PRESS_INSET_VERTICAL = 6.dp
