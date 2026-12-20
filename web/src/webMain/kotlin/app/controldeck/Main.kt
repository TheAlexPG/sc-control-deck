package app.controldeck

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.window.ComposeViewport
import app.controldeck.platform.LocalStore
import app.controldeck.platform.deckFont
import app.controldeck.platform.fontFiles
import app.controldeck.text.Language
import app.controldeck.ui.DeckApp
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.khronos.webgl.ArrayBuffer
import org.w3c.xhr.ARRAYBUFFER
import org.w3c.xhr.XMLHttpRequest
import org.w3c.xhr.XMLHttpRequestResponseType

private val fonts = listOf(
    "advent", "exo2", "geologica", "jura", "kelly", "oswald", "play_bold", "play_regular", "rubik", "russo",
    "sofia_scond", "sofia_xcond", "tektur", "unbounded", "symbols",
)

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    MainScope().launch {
        try {
            fonts.map { async { fontFiles[it] = download("fonts/$it.ttf") } }.awaitAll()
        } catch (e: LoadFailure) {
            showBootMessage(Language.of(LocalStore.read("language")).strings.notLoaded)
            return@launch
        }
        val model = DeckViewModel(LocalStore, BrowserGame(), browser = true)
        // The address from the QR code carries the key after #. It is kept there, so that a bookmark or a
        // home screen icon keeps working. Browsers do not send this part of an address to the server.
        fun takeKey() = window.location.hash.removePrefix("#").takeIf { it.isNotBlank() }
            ?.let { if (it != model.settings.value.passphrase) model.setPassphrase(it) }
        takeKey()
        window.addEventListener("hashchange") { takeKey() }
        ComposeViewport("deck") {
            // The deck's typefaces have no arrows, stars or marks. Nothing is fetched from the internet for them.
            val resolver = LocalFontFamilyResolver.current
            var ready by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                resolver.preload(FontFamily(deckFont("symbols")))
                ready = true
                document.getElementById("boot")?.remove()
            }
            if (ready) DeckApp(model)
        }
    }
}

private class LoadFailure : Exception()

private suspend fun download(path: String): ByteArray = suspendCancellableCoroutine { wait ->
    val request = XMLHttpRequest()
    request.open("GET", path)
    request.responseType = XMLHttpRequestResponseType.ARRAYBUFFER
    request.onload = {
        if (request.status.toInt() == 200) wait.resume((request.response as ArrayBuffer).bytes())
        else wait.resumeWithException(LoadFailure())
    }
    request.onerror = { wait.resumeWithException(LoadFailure()) }
    request.send()
}

private fun showBootMessage(text: String) {
    document.getElementById("boot")?.textContent = text
}
