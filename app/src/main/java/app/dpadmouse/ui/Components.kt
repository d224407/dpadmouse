@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.dpadmouse.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.dpadmouse.MouseHub
import app.dpadmouse.R
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Current navigation, so screens can show a back button without passing it around. */
val LocalNav = staticCompositionLocalOf<Nav?> { null }

private val BIG = 24.dp
private val SMALL = 6.dp

/** Position of a row inside a [PrefGroup]; decides which corners are round. */
class RowPos(val index: Int, val count: Int) {
    val first get() = index == 0
    val last get() = index == count - 1
}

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

/** Gives focus to this element once it is on screen (TV only; phones keep touch behaviour). */
@Composable
fun Modifier.autoFocus(enabled: Boolean = true): Modifier {
    val fr = remember { FocusRequester() }
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        repeat(3) {
            if (runCatching { fr.requestFocus() }.isSuccess) return@LaunchedEffect
            delay(80)
        }
    }
    return focusRequester(fr)
}

/** A corner size that springs between [rest] and [activeSize] (expressive shape morph). */
@Composable
fun morphCorner(rest: Dp, active: Boolean, activeSize: Dp = BIG): Dp {
    val v by animateDpAsState(
        targetValue = if (active) activeSize else rest,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "corner"
    )
    return v.value.coerceAtLeast(0f).dp
}

@Composable
private fun focusScale(focused: Boolean, amount: Float = 1.03f): Float {
    val tv = LocalIsTv.current
    val s by animateFloatAsState(
        targetValue = if (focused && tv) amount else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "scale"
    )
    return s
}

// ---------------------------------------------------------------------- screens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrefScreen(title: String, content: @Composable ColumnScope.() -> Unit) {
    if (LocalIsTv.current) TvPrefScreen(title, content) else PhonePrefScreen(title, content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhonePrefScreen(title: String, content: @Composable ColumnScope.() -> Unit) {
    val nav = LocalNav.current
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (nav?.canPop == true) {
                        IconButton(onClick = { nav.pop() }) {
                            Icon(painterResource(R.drawable.ic_back), contentDescription = null)
                        }
                    }
                },
                scrollBehavior = scroll
            )
        }
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
            ) {
                content()
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

/** Leanback-style settings page: title on the left, focusable content on the right, overscan-safe margins. */
@Composable
private fun TvPrefScreen(title: String, content: @Composable ColumnScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(3) {
            if (runCatching { focus.requestFocus() }.isSuccess) return@LaunchedEffect
            delay(80)
        }
    }
    Row(Modifier.fillMaxSize().background(cs.surface).padding(horizontal = 48.dp, vertical = 27.dp)) {
        Column(Modifier.weight(0.34f).padding(end = 40.dp, top = 24.dp)) {
            Text(title, style = MaterialTheme.typography.displaySmall, color = cs.onSurface)
        }
        Column(
            Modifier.weight(0.66f).fillMaxHeight().focusRequester(focus).focusGroup()
                .verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            content()
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
fun PrefHeader(text: String) {
    val tv = LocalIsTv.current
    Text(
        text,
        style = if (tv) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp)
    )
}

// ---------------------------------------------------------------------- grouped rows

class PrefGroupScope {
    internal val rows = mutableListOf<@Composable (RowPos) -> Unit>()
    fun row(content: @Composable (RowPos) -> Unit) { rows += content }
}

@Composable
fun PrefGroup(content: PrefGroupScope.() -> Unit) {
    val rows = PrefGroupScope().apply(content).rows
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEachIndexed { i, row -> row(RowPos(i, rows.size)) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PrefRow(
    title: String,
    pos: RowPos,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val tv = LocalIsTv.current
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val pressed by src.collectIsPressedAsState()
    val active = focused || pressed
    val top = morphCorner(if (pos.first) BIG else SMALL, active)
    val bottom = morphCorner(if (pos.last) BIG else SMALL, active)
    val shape = RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)
    val container by animateColorAsState(
        targetValue = if (focused) cs.secondaryContainer else cs.surfaceContainer,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "rowColor"
    )
    val content = if (focused) cs.onSecondaryContainer else cs.onSurface
    val scale = focusScale(focused)

    val interaction = when {
        onClick != null -> Modifier.combinedClickable(
            interactionSource = src, indication = LocalIndication.current, enabled = enabled,
            role = Role.Button, onClick = onClick, onLongClick = onLongClick
        )
        tv -> Modifier.focusable(interactionSource = src) // info rows stay reachable so the list can scroll
        else -> Modifier
    }
    Box(
        modifier.fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else 0.5f }
            .clip(shape)
            .background(container)
            .then(if (focused) Modifier.border(if (tv) 3.dp else 2.dp, cs.primary, shape) else Modifier)
            .then(interaction)
    ) {
        CompositionLocalProvider(LocalContentColor provides content) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = if (tv) 80.dp else 64.dp)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = if (tv) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge)
                    if (summary != null) {
                        Text(
                            summary,
                            style = if (tv) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                            color = content.copy(alpha = 0.72f)
                        )
                    }
                }
                trailing?.invoke()
            }
        }
    }
}

@Composable
fun PrefSwitch(title: String, pos: RowPos, checked: Boolean, summary: String? = null, onChange: (Boolean) -> Unit) {
    PrefRow(
        title, pos, summary = summary, onClick = { onChange(!checked) },
        trailing = { ExpSwitch(checked) }
    )
}

/** Switch with a check mark in the thumb. Display only: the row handles the click. */
@Composable
fun ExpSwitch(checked: Boolean) {
    Switch(
        checked = checked,
        onCheckedChange = null,
        thumbContent = if (checked) {
            { Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
        } else null
    )
}

@Composable
fun PrefSlider(title: String, pos: RowPos, value: Int, onChange: (Int) -> Unit) {
    val tv = LocalIsTv.current
    var focused by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(
        topStart = if (pos.first) BIG else SMALL, topEnd = if (pos.first) BIG else SMALL,
        bottomStart = if (pos.last) BIG else SMALL, bottomEnd = if (pos.last) BIG else SMALL
    )
    Surface(
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.hasFocus },
        shape = shape,
        color = if (focused) cs.secondaryContainer else cs.surfaceContainer,
        border = if (focused) BorderStroke(if (tv) 3.dp else 2.dp, cs.primary) else null
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = if (tv) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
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
    Icon(
        painterResource(R.drawable.ic_chevron), contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
fun KeyChip(text: String) {
    val tv = LocalIsTv.current
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Text(
            text,
            style = if (tv) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

// ---------------------------------------------------------------------- cards and buttons

/** Large tappable card (hero, setup options). Morphs its corners on press and focus. */
@Composable
fun ExpCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    content: @Composable () -> Unit
) {
    val tv = LocalIsTv.current
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val pressed by src.collectIsPressedAsState()
    val corner = morphCorner(32.dp, pressed || focused, activeSize = 20.dp)
    val container by animateColorAsState(
        targetValue = if (emphasized) cs.primaryContainer else cs.surfaceContainerHigh,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "cardColor"
    )
    val scale = focusScale(focused, 1.02f)
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale },
        shape = RoundedCornerShape(corner),
        color = container,
        contentColor = if (emphasized) cs.onPrimaryContainer else cs.onSurface,
        border = if (focused) BorderStroke(if (tv) 4.dp else 3.dp, cs.primary) else null,
        interactionSource = src
    ) {
        Box(Modifier.padding(if (tv) 32.dp else 24.dp)) { content() }
    }
}

enum class BtnKind { FILLED, TONAL, OUTLINED, TEXT }

@Composable
fun ExpButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: BtnKind = BtnKind.FILLED,
    enabled: Boolean = true,
    icon: Int? = null
) {
    val tv = LocalIsTv.current
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val pressed by src.collectIsPressedAsState()
    val corner = morphCorner(if (tv) 28.dp else 24.dp, pressed || focused, activeSize = 12.dp)
    val container = when (kind) {
        BtnKind.FILLED -> cs.primary
        BtnKind.TONAL -> cs.secondaryContainer
        else -> Color.Transparent
    }
    val content = when (kind) {
        BtnKind.FILLED -> cs.onPrimary
        BtnKind.TONAL -> cs.onSecondaryContainer
        else -> cs.primary
    }
    val border = when {
        focused -> BorderStroke(3.dp, cs.onSurface)
        kind == BtnKind.OUTLINED -> BorderStroke(1.dp, cs.outline)
        else -> null
    }
    val scale = focusScale(focused, 1.05f)
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = if (tv) 56.dp else 48.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else 0.4f },
        shape = RoundedCornerShape(corner),
        color = container,
        contentColor = content,
        border = border,
        interactionSource = src
    ) {
        Row(
            Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            if (icon != null) Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
            if (text.isNotEmpty()) {
                Text(text, style = if (tv) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge)
            }
        }
    }
}
