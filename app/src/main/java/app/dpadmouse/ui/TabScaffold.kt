package app.dpadmouse.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.dpadmouse.R
import app.dpadmouse.Strings

private class Tab(val page: Page, val icon: Int, val label: String)

/** Navigation rail (bar on narrow screens) around the three tabs; other pages use the whole screen. */
@Composable
fun TabScaffold(
    page: Page,
    compact: Boolean,
    onSelect: (Page) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit
) {
    val tabs = listOf(
        Tab(Page.MAIN, R.drawable.ic_home, Strings.tabHome),
        Tab(Page.KEYS, R.drawable.ic_keyboard, Strings.tabKeys),
        Tab(Page.SETTINGS, R.drawable.ic_settings, Strings.tabSettings)
    )
    val shown = tabs.any { it.page == page }
    // One layout for every page, so the content keeps its state when the bar appears or goes away.
    if (compact) {
        Column(modifier) {
            content(Modifier.weight(1f))
            if (shown) {
                NavigationBar(windowInsets = WindowInsets(0, 0, 0, 0)) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = tab.page == page,
                            onClick = { onSelect(tab.page) },
                            icon = { Icon(painterResource(tab.icon), null) },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("tab_${tab.page.name}").focusRing()
                        )
                    }
                }
            }
        }
    } else {
        Row(modifier) {
            if (shown) {
                NavigationRail(containerColor = Color.Transparent, windowInsets = WindowInsets(0, 0, 0, 0)) {
                    tabs.forEach { tab ->
                        NavigationRailItem(
                            selected = tab.page == page,
                            onClick = { onSelect(tab.page) },
                            icon = { Icon(painterResource(tab.icon), null) },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("tab_${tab.page.name}").focusRing()
                        )
                    }
                }
            }
            content(Modifier.weight(1f))
        }
    }
}

/** The default Material focus tint is too faint to follow with a remote from across a room. */
@Composable
private fun Modifier.focusRing(): Modifier {
    var focused by remember { mutableStateOf(false) }
    val color = if (focused) MaterialTheme.colorScheme.onSurface else Color.Transparent
    return onFocusChanged { focused = it.hasFocus }.border(3.dp, color, RoundedCornerShape(16.dp))
}
