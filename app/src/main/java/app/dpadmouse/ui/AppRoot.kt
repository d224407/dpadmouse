package app.dpadmouse.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import app.dpadmouse.MouseHub
import app.dpadmouse.Strings

enum class Route { HOME, KEYS, PROTECTED, SETUP, DIAG, LOG }

class Nav(private val stack: SnapshotStateList<Route>) {
    val current: Route get() = stack.last()
    val canPop: Boolean get() = stack.size > 1
    fun push(r: Route) { stack.add(r) }
    fun pop() { if (canPop) stack.removeAt(stack.lastIndex) }
    fun home() { stack.clear(); stack.add(Route.HOME) }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppRoot(onExit: () -> Unit) {
    val prefs = MouseHub.prefs
    var langRev by remember { mutableIntStateOf(0) }
    val stack = remember { mutableStateListOf(if (prefs.setupDone) Route.HOME else Route.SETUP) }
    val nav = remember { Nav(stack) }

    BackHandler { if (nav.canPop) nav.pop() else onExit() }

    DpadTheme {
        val ms = MaterialTheme.motionScheme
        CompositionLocalProvider(LocalNav provides nav) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                AnimatedContent(
                    targetState = nav.current,
                    transitionSpec = {
                        (fadeIn(ms.defaultEffectsSpec()) + scaleIn(ms.defaultSpatialSpec(), initialScale = 0.96f)) togetherWith
                            fadeOut(ms.fastEffectsSpec())
                    },
                    label = "route"
                ) { route ->
                    key(langRev) {
                        when (route) {
                            Route.HOME -> HomeScreen(nav) { code ->
                                Strings.lang = code
                                prefs.language = code
                                langRev++
                            }
                            Route.KEYS -> KeysScreen()
                            Route.PROTECTED -> ProtectedScreen()
                            Route.SETUP -> SetupScreen(nav)
                            Route.DIAG -> DiagnosticsScreen(nav)
                            Route.LOG -> LogScreen()
                        }
                    }
                }
            }
        }
    }
}
