package app.controldeck

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.result.contract.ActivityResultContracts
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
import app.controldeck.glossary.GlossaryFiles
import app.controldeck.telemetry.GrpcGame
import app.controldeck.telemetry.PairFile
import app.controldeck.ui.DeckApp

class MainActivity : ComponentActivity() {
    private val model: DeckViewModel by viewModels {
        viewModelFactory {
            initializer { DeckViewModel(Preferences(getSharedPreferences("deck", MODE_PRIVATE)), GrpcGame()) }
        }
    }

    private val chooseLocalized = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onLocalizedChosen(uri)
    }
    private val chooseEnglish = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onEnglishChosen(uri)
    }
    private var pendingLocalized: ByteArray? = null
    private var pendingName: String = "global.ini"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model.chooseGlossary = { chooseLocalized.launch(arrayOf("*/*")) }
        model.forgetGlossary = {
            pendingLocalized = null
            GlossaryFiles.clear(applicationContext)
        }
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { DeckApp(model) }
    }

    override fun onResume() {
        super.onResume()
        PairFile.take(getExternalFilesDir(null))?.let { model.setPassphrase(it); model.retry() }
        loadGlossaryAutomatically()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        loadGlossaryAutomatically()
    }

    private fun loadGlossaryAutomatically() {
        Thread {
            val loaded = GlossaryFiles.loadAutomatic(applicationContext, model.settings.value.language.tag)
            if (loaded != null) runOnUiThread { model.setGlossary(loaded.glossary, loaded.label) }
        }.start()
    }

    private fun readChosen(uri: Uri): ByteArray? = runCatching {
        contentResolver.openInputStream(uri)?.use { input ->
            // global.ini is about 10-13 MB in current game builds; do not read an arbitrary huge file.
            val buffer = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(64 * 1024)
            var total = 0
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                total += n
                if (total > 32 * 1024 * 1024) return null
                buffer.write(chunk, 0, n)
            }
            buffer.toByteArray()
        }
    }.getOrNull()

    private fun onLocalizedChosen(uri: Uri) {
        val name = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "global.ini" } ?: "global.ini"
        Thread {
            val localized = readChosen(uri)
            if (localized == null) return@Thread
            val englishFile = GlossaryFiles.cachedEnglish(applicationContext)
            val english = englishFile?.let(GlossaryFiles::readText)?.toByteArray(Charsets.UTF_8)
            if (english != null) {
                val glossary = GlossaryFiles.save(applicationContext, english, localized)
                if (glossary != null) runOnUiThread { model.setGlossary(glossary, name) }
            } else {
                pendingLocalized = localized
                pendingName = name
                runOnUiThread {
                    model.glossaryNeedsEnglish(name)
                    chooseEnglish.launch(arrayOf("*/*"))
                }
            }
        }.start()
    }

    private fun onEnglishChosen(uri: Uri) {
        Thread {
            val english = readChosen(uri) ?: return@Thread
            val localized = pendingLocalized ?: return@Thread
            val glossary = GlossaryFiles.save(applicationContext, english, localized)
            if (glossary != null) {
                pendingLocalized = null
                runOnUiThread { model.setGlossary(glossary, pendingName) }
            } else {
                runOnUiThread { model.glossaryNeedsEnglish(pendingName) }
            }
        }.start()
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
