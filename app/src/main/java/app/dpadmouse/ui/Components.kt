package app.dpadmouse.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import app.dpadmouse.MouseHub
import kotlin.math.roundToInt

private val BIG = 24.dp
private val SMALL = 6.dp

/** Rounded outer corners and tight inner corners, like grouped rows in system Preferences. */
fun segmentShape(index: Int, count: Int): Shape = RoundedCornerShape(
    topStart = if (index == 0) BIG else SMALL,
    topEnd = if (index == 0) BIG else SMALL,
    bottomStart = if (index == count - 1) BIG else SMALL,
    bottomEnd = if (index == count - 1) BIG else SMALL
)

/** Re-composes the caller whenever [MouseHub] reports a change (state, errors, service binding). */
@Composable
fun rememberHubTick(): Int {
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val l: () -> Unit = { tick++ }
        MouseHub.addListener(l)
        onDispose { MouseHub.removeListener(l) }
    }
    return tick
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PrefScreen(title: String, content: @Composable ColumnScope.() -> Unit) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = { LargeFlexibleTopAppBar(title = { Text(title) }, scrollBehavior = scroll) }
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)
        ) {
            content()
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
fun PrefHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp)
    )
}

class PrefGroupScope {
    internal val rows = mutableListOf<@Composable (Shape) -> Unit>()
    fun row(content: @Composable (Shape) -> Unit) { rows += content }
}

@Composable
fun PrefGroup(content: PrefGroupScope.() -> Unit) {
    val rows = PrefGroupScope().apply(content).rows
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEachIndexed { i, row -> row(segmentShape(i, rows.size)) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PrefRow(
    title: String,
    shape: Shape,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val cs = MaterialTheme.colorScheme
    val container = if (focused) cs.secondaryContainer else cs.surfaceContainer
    val border = if (focused) BorderStroke(2.dp, cs.primary) else null
    val body: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (summary != null) {
                    Text(summary, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
            }
            trailing?.invoke()
        }
    }
    when {
        onClick != null && onLongClick != null -> Box(
            modifier.fillMaxWidth().clip(shape).background(container)
                .then(if (border != null) Modifier.border(border, shape) else Modifier)
                .combinedClickable(
                    interactionSource = src, indication = LocalIndication.current, enabled = enabled,
                    onClick = onClick, onLongClick = onLongClick
                )
        ) { body() }
        onClick != null -> Surface(
            onClick = onClick, modifier = modifier.fillMaxWidth(), enabled = enabled, shape = shape,
            color = container, border = border, interactionSource = src, content = body
        )
        else -> Surface(modifier = modifier.fillMaxWidth(), shape = shape, color = container, content = body)
    }
}

@Composable
fun PrefSwitch(title: String, shape: Shape, checked: Boolean, summary: String? = null, onChange: (Boolean) -> Unit) {
    PrefRow(
        title, shape, summary = summary, onClick = { onChange(!checked) },
        trailing = { Switch(checked = checked, onCheckedChange = null) }
    )
}

@Composable
fun PrefSlider(title: String, shape: Shape, value: Int, onChange: (Int) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.hasFocus },
        shape = shape,
        color = if (focused) cs.secondaryContainer else cs.surfaceContainer,
        border = if (focused) BorderStroke(2.dp, cs.primary) else null
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text("$value / 100", style = MaterialTheme.typography.bodyMedium, color = cs.primary)
            }
            Slider(
                value = value.toFloat(),
                onValueChange = { onChange(it.roundToInt()) },
                valueRange = 1f..100f,
                steps = 98
            )
        }
    }
}

@Composable
fun Chevron() {
    Text("\u203A", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
