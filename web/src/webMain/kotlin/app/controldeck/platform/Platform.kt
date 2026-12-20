package app.controldeck.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import app.controldeck.Store
import kotlinx.browser.localStorage

// What the shared deck needs from the browser. app/ has a file with the same functions for Android.

/** Filled before the deck starts, see main(). */
val fontFiles = mutableMapOf<String, ByteArray>()

fun deckFont(file: String, weight: FontWeight = FontWeight.Normal, variable: Boolean = false): Font = Font(
    identity = "$file-${weight.weight}", data = fontFiles.getValue(file), weight = weight, style = FontStyle.Normal,
    variationSettings = if (variable) FontVariation.Settings(FontVariation.weight(weight.weight)) else FontVariation.Settings(),
)

/** One line of type that is measured and drawn many times a second. */
class LineType(
    private val measurer: TextMeasurer, private val density: Density, private val style: TextStyle, align: TextAlign,
) {
    private val anchor = when (align) { TextAlign.Start -> 0f; TextAlign.End -> 1f; else -> .5f }
    private var shown: TextLayoutResult? = null
    private var shownText = ""

    var size = 16f
        set(value) { if (field != value) { field = value; shown = null } }
    val height: Float get() = layout("0").size.height.toFloat()
    fun width(text: String): Float = layout(text).multiParagraph.maxIntrinsicWidth

    private fun layout(text: String) =
        measurer.measure(text, style.copy(fontSize = with(density) { size.toSp() }), softWrap = false, maxLines = 1)

    fun DrawScope.draw(text: String, x: Float, top: Float) {
        val line = shown?.takeIf { shownText == text } ?: layout(text).also { shown = it; shownText = text }
        drawText(line, topLeft = Offset(x - line.size.width * anchor, top))
    }
}

@Composable
fun rememberLineType(font: FontFamily, weight: FontWeight, color: Color, align: TextAlign): () -> LineType {
    val measurer = rememberTextMeasurer(32)
    val density = LocalDensity.current
    return remember(measurer, density, font, weight, color, align) {
        val style = TextStyle(color = color, fontFamily = font, fontWeight = weight, fontFeatureSettings = "tnum");
        { LineType(measurer, density, style, align) }
    }
}

object LocalStore : Store {
    override fun read(key: String): String? = localStorage.getItem("deck.$key")
    override fun write(values: Map<String, String>) = values.forEach { (key, value) -> localStorage.setItem("deck.$key", value) }
}

/** A page has one thread. */
inline fun <T> locked(lock: Any, block: () -> T): T = block()
