package app.dpadmouse.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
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

@Composable
fun AppRoot(onExit: () -> Unit) {
    val prefs = MouseHub.prefs
    var langRev by remember { mutableIntStateOf(0) }
    val stack = remember { mutableStateListOf(if (prefs.setupDone) Route.HOME else Route.SETUP) }
    val nav = remember { Nav(stack) }

    BackHandler { if (nav.canPop) nav.pop() else onExit() }

    DpadTheme {
        key(langRev) {
            when (nav.current) {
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
