package app.controldeck.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import app.controldeck.platform.rememberLineType
import app.controldeck.style.DeckFonts

/** Only a change in the selected field invalidates its consumer. Keep the State until the point of use. */
@Composable
internal fun <T, R> State<T>.select(read: (T) -> R): State<R> =
    remember(this, read) { derivedStateOf(structuralEqualityPolicy()) { read(value) } }

/**
 * A fixed slot for a single live line. Neither the text nor its width participates in layout.
 * Keep tabular figures at a constant size within a digit count, including seven-digit jumps.
 */
@Composable
internal fun LiveText(
    value: State<String>, modifier: Modifier, color: Color, max: TextUnit,
    font: FontFamily = DeckFonts.Play, align: TextAlign = TextAlign.Center, speed: Boolean = false,
) {
    val newType = rememberLineType(font, FontWeight.Bold, color, align)
    val least = LocalForm.current.smallest
    val drawing = remember(value, newType, max, least, align, speed) {
        Modifier.graphicsLayer().drawWithCache {
            val type = newType()
            type.size = max.toPx()
            val minimum = least.toPx()
            val large = (type.size * minOf(1f, size.height / type.height)).coerceAtLeast(minimum)
            type.size = large
            val digit = if (speed) (0..9).maxOf { type.width(it.toString()) } else 0f
            val x = when (align) {
                TextAlign.Start -> 0f
                TextAlign.End -> size.width
                else -> size.width / 2
            }
            var previous = ""
            var top = 0f
            onDrawBehind {
                val line = value.value
                if (line.isEmpty()) return@onDrawBehind
                if (line != previous) {
                    if (!speed || line.length != previous.length) {
                        type.size = large
                        val width = if (speed) {
                            var digits = 0
                            var punctuation = 0f
                            for (i in line.indices) {
                                if (line[i].isDigit()) digits++ else punctuation += type.width(line[i].toString())
                            }
                            digit * maxOf(3, digits) + punctuation
                        } else type.width(line)
                        val fit = large * minOf(1f, size.width * .97f / width)
                        type.size = if (speed) fit else fit.coerceAtLeast(minimum)
                        top = (size.height - type.height) / 2
                    }
                    previous = line
                }
                with(type) { draw(line, x, top) }
            }
        }
    }
    Spacer(modifier.then(drawing).semantics { text = AnnotatedString(value.value) })
}
