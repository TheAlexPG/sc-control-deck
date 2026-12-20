package app.controldeck

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.controldeck.platform.Preferences
import app.controldeck.telemetry.GrpcGame
import app.controldeck.telemetry.PairFile
import app.controldeck.ui.DeckApp

class MainActivity : ComponentActivity() {
    private val model: DeckViewModel by viewModels {
        viewModelFactory {
            initializer { DeckViewModel(Preferences(getSharedPreferences("deck", MODE_PRIVATE)), GrpcGame()) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { DeckApp(model) }
    }

    override fun onResume() {
        super.onResume()
        PairFile.take(getExternalFilesDir(null))?.let { model.setPassphrase(it); model.retry() }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
