package app.controldeck.platform

import android.content.SharedPreferences
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.edit
import app.controldeck.R
import app.controldeck.Store

// What the shared deck needs from Android. web/ has a file with the same functions for the browser.

private val files = mapOf(
    "advent" to R.font.advent, "exo2" to R.font.exo2, "geologica" to R.font.geologica, "jura" to R.font.jura,
    "kelly" to R.font.kelly, "oswald" to R.font.oswald, "play_bold" to R.font.play_bold,
    "play_regular" to R.font.play_regular, "rubik" to R.font.rubik, "russo" to R.font.russo,
    "sofia_scond" to R.font.sofia_scond, "sofia_xcond" to R.font.sofia_xcond, "tektur" to R.font.tektur,
    "unbounded" to R.font.unbounded,
)

@OptIn(ExperimentalTextApi::class)
fun deckFont(file: String, weight: FontWeight = FontWeight.Normal, variable: Boolean = false): Font =
    if (variable) Font(files.getValue(file), weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    else Font(files.getValue(file), weight)

/** One line of type that is measured and drawn many times a second, without a layout pass. */
class LineType(typeface: Typeface, color: Color, align: TextAlign) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        this.typeface = typeface
        this.color = color.toArgb()
        textAlign = when (align) {
            TextAlign.Start -> Paint.Align.LEFT
            TextAlign.End -> Paint.Align.RIGHT
            else -> Paint.Align.CENTER
        }
        fontFeatureSettings = "tnum"
    }
    private var ascent = 0f
    var size: Float
        get() = paint.textSize
        set(value) { paint.textSize = value; ascent = paint.ascent() }
    val height: Float get() = paint.descent() - ascent
    fun width(text: String): Float = paint.measureText(text)
    fun DrawScope.draw(text: String, x: Float, top: Float) =
        drawContext.canvas.nativeCanvas.drawText(text, x, top - ascent, paint)
}

@Composable
fun rememberLineType(font: FontFamily, weight: FontWeight, color: Color, align: TextAlign): () -> LineType {
    val typeface = LocalFontFamilyResolver.current.resolve(font, weight).value as Typeface
    return remember(typeface, color, align) { { LineType(typeface, color, align) } }
}

class Preferences(private val prefs: SharedPreferences) : Store {
    // Version 0.2.0 and older stored switches as booleans.
    override fun read(key: String): String? {
        val saved = prefs.all[key]?.toString()
        if (saved != null || key != "language") return saved
        // First launch on Android: follow the tablet's UI language instead of
        // always starting in English. An explicit EN/UK/RU choice is stored as
        // "language" and always wins. Unknown system languages still fall back
        // to English in Language.of().
        return java.util.Locale.getDefault().toLanguageTag()
    }
    override fun write(values: Map<String, String>) = prefs.edit { values.forEach { (key, value) -> putString(key, value) } }
}

/** The painter thread and the screen share a cache. */
inline fun <T> locked(lock: Any, block: () -> T): T = synchronized(lock, block)
