package app.dpadmouse

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.dpadmouse.ui.AppRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (DebugTools.ENABLED) DebugTools.requestStorageAccess(this)
        setContent { AppRoot(onExit = { finish() }) }
    }
}
