package app.controldeck.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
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
    val typeface = LocalFontFamilyResolver.current.resolve(font, FontWeight.Bold).value as Typeface
    val drawing = remember(value, typeface, color, max, align, speed) {
        Modifier.graphicsLayer().drawWithCache {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                this.typeface = typeface
                this.color = color.toArgb()
                textAlign = when (align) {
                    TextAlign.Start -> Paint.Align.LEFT
                    TextAlign.End -> Paint.Align.RIGHT
                    else -> Paint.Align.CENTER
                }
                fontFeatureSettings = "tnum"
                textSize = max.toPx()
            }
            val minimum = 14.sp.toPx()
            val large = (paint.textSize * minOf(1f, size.height / (paint.descent() - paint.ascent())))
                .coerceAtLeast(minimum)
            paint.textSize = large
            val digit = if (speed) (0..9).maxOf { paint.measureText(it.toString()) } else 0f
            val x = when (align) {
                TextAlign.Start -> 0f
                TextAlign.End -> size.width
                else -> size.width / 2
            }
            var previous = ""
            var baseline = 0f
            onDrawBehind {
                val line = value.value
                if (line.isEmpty()) return@onDrawBehind
                if (line != previous) {
                    if (!speed || line.length != previous.length) {
                        paint.textSize = large
                        val width = if (speed) {
                            var digits = 0
                            var punctuation = 0f
                            for (i in line.indices) {
                                if (line[i].isDigit()) digits++ else punctuation += paint.measureText(line, i, i+1)
                            }
                            digit * maxOf(3, digits) + punctuation
                        } else paint.measureText(line)
                        val fit = large * minOf(1f, size.width * .97f / width)
                        paint.textSize = if (speed) fit else fit.coerceAtLeast(minimum)
                        baseline = (size.height - paint.ascent() - paint.descent()) / 2
                    }
                    previous = line
                }
                drawContext.canvas.nativeCanvas.drawText(line, x, baseline, paint)
            }
        }
    }
    Spacer(modifier.then(drawing).semantics { text = AnnotatedString(value.value) })
}
