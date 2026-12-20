package app.controldeck.style

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** The light source follows the instrument recess in each assembly. */
fun Modifier.deckBackdrop(style: DeckStyle) = surface(style, Surface.Backdrop)

internal fun DrawScope.paintBackdrop(style: DeckStyle) {
    val c = style.colors
    val w = size.width
    val h = size.height
    val focus = .48f
    val light = style.hero == HeroKind.Porcelain
    val well = Brush.radialGradient(
        0f to if (light) c.panel else c.edge.copy(.46f),
        .64f to c.ground, 1f to if (light) c.track else Color.Black.copy(.48f),
        center = Offset(w * focus, h * .44f), radius = w * .66f,
    )
    val sheen = Brush.verticalGradient(
        0f to Color.White.copy(if (light) .45f else .045f),
        .2f to Color.Transparent, .8f to Color.Transparent, 1f to Color.Black.copy(.09f),
    )
    val engraving = Path()
    val fill = Path()
    val pitch = 32.dp.toPx()
    with(engraving) {
        when (style.backdrop) {
            Backdrop.Grid, Backdrop.Scanlines, Backdrop.Dots -> {
                val step = if (style.backdrop == Backdrop.Scanlines) pitch / 6 else pitch
                for (i in 0..(h / step).toInt()) {
                    val y = i * step
                    if (style.backdrop != Backdrop.Dots) {
                        moveTo(0f, y)
                        lineTo(w, y)
                    } else for (j in 0..(w / step).toInt()) {
                        moveTo(j * step, y)
                        lineTo(j * step + 2.dp.toPx(), y)
                    }
                }
                if (style.backdrop == Backdrop.Grid) for (i in 0..(w / step).toInt()) {
                    moveTo(i * step, 0f)
                    lineTo(i * step, h)
                }
            }
            Backdrop.Hazard, Backdrop.Plates -> {
                for (i in 0..6) {
                    val x = w * i / 6
                    moveTo(x, 0f)
                    lineTo(x, h * .27f)
                    lineTo(x + pitch, h * .27f + pitch)
                    lineTo(x + pitch, h)
                }
                if (style.backdrop == Backdrop.Hazard) for (i in 0..(w / pitch).toInt()) {
                    val x = i * pitch
                    fill.moveTo(x, 0f)
                    fill.lineTo(x + pitch * .48f, 0f)
                    fill.lineTo(x + pitch * .28f, pitch * .2f)
                    fill.lineTo(x - pitch * .2f, pitch * .2f)
                    fill.close()
                }
            }
            Backdrop.Contours -> repeat(30) {
                val y = it * h / 26
                moveTo(0f, y)
                cubicTo(w * .38f, y - h * .4f, w * .56f, h - y * .6f, w, y - h * .19f)
            }
            Backdrop.Rays -> repeat(8) {
                val x = w * it * .2f
                moveTo(x, 0f)
                lineTo(x - w * .54f, h)
                fill.moveTo(x, 0f)
                fill.lineTo(x + w * .06f, 0f)
                fill.lineTo(x - w * .54f, h)
                fill.close()
            }
            Backdrop.Plain -> repeat(9) {
                moveTo(0f, h * .24f + it * pitch / 4)
                cubicTo(w * .45f, h * .78f, w * .65f, h * .48f, w, h * (.55f + it * .012f))
            }
        }
    }
    val stroke = Stroke(.7.dp.toPx())
    drawRect(c.ground)
    drawRect(well)
    if (style.hero == HeroKind.Salvage) wornSteel()
    else drawRect(grain(style.hero), alpha = .77f)
    drawPath(engraving, c.accent.copy(if (light) .10f else .062f), style = stroke)
    drawPath(fill, (if (style.hero == HeroKind.Jaws) c.secondary else c.accent).copy(if (style.backdrop == Backdrop.Hazard) .42f else .035f))
    drawRect(sheen)
}
