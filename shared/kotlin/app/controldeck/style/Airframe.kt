package app.controldeck.style

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import app.controldeck.style.HeroKind.*

/** Half profiles from nose to tail. Coordinates are percentages of the local drawing square. */
internal class Airframe(kind: HeroKind, ground: Boolean, span: Float) {
    private val d = span / 100f
    private val outline = Stroke(1.65f * d)
    private val detail = Stroke(1.2f * d)
    private val shell = Path()
    private val seams = Path()
    private val canopy = Path()
    private val nose: Float
    private val tail: Float
    private fun Offset.mirror(sign: Int) = Offset((50 + x * sign) * d, y * d)

    init {
        // Each profile owns its wing sweep, engine placement and tail cut.
        val profile = if (ground) intArrayOf(0,4, 19,9, 22,20, 33,20, 33,44, 25,44,
            25,57, 35,57, 35,89, 21,89, 19,96, 0,96)
        else when (kind) {
            Orbit -> intArrayOf(0,2, 7,17, 10,39, 22,45, 25,31, 30,36, 32,53, 46,65, 46,76, 30,72, 28,90, 16,90, 15,78, 9,81, 7,96, 0,96)
            Armour -> intArrayOf(0,3, 10,9, 13,30, 21,42, 25,24, 32,20, 36,50, 46,57, 46,74, 33,73, 26,94, 11,94, 8,84, 0,84)
            Carrier -> intArrayOf(0,1, 6,17, 8,38, 38,52, 45,41, 45,71, 14,67, 13,77, 22,86, 22,93, 6,89, 0,96)
            Salvage -> intArrayOf(0,5, 11,5, 16,36, 25,42, 29,24, 38,24, 42,36, 42,77, 37,91, 24,91, 24,74, 14,74, 12,97, 0,97)
            Porcelain -> intArrayOf(0,2, 6,12, 12,34, 22,48, 36,60, 42,71, 44,84, 33,78, 13,68, 10,82, 16,95, 0,88)
            Nacelle -> intArrayOf(0,3, 7,7, 11,17, 11,38, 27,47, 29,32, 36,35, 37,53, 48,65, 48,72, 12,66, 9,81, 21,89, 21,95, 0,90)
            Cargo -> intArrayOf(0,5, 13,5, 19,13, 19,26, 32,26, 39,33, 39,72, 33,80, 25,80, 25,61, 17,61, 17,91, 0,96)
            Visor -> intArrayOf(0,1, 8,27, 14,38, 36,22, 29,52, 45,89, 22,76, 14,61, 8,93, 0,98)
            Jaws -> intArrayOf(0,7, 14,7, 14,29, 23,29, 23,13, 38,13, 43,28, 43,52, 35,52, 35,87, 19,87, 19,72, 13,72, 13,95, 0,95)
            Binnacle -> intArrayOf(0,3, 11,17, 15,37, 41,42, 47,53, 29,80, 19,80, 17,70, 10,89, 0,96)
            Seed -> intArrayOf(0,2, 9,17, 14,36, 25,42, 32,25, 30,10, 42,31, 43,45, 35,64, 19,76, 9,92, 0,98)
            Crystal -> intArrayOf(0,1, 10,35, 19,45, 41,12, 34,49, 44,61, 25,57, 17,84, 10,71, 0,98)
            Filigree -> intArrayOf(0,3, 12,16, 14,29, 27,39, 39,27, 44,42, 39,60, 30,67, 26,85, 15,79, 10,65, 0,97)
            Tool -> intArrayOf(0,4, 13,15, 13,43, 33,33, 40,38, 40,79, 32,86, 19,80, 14,91, 0,91)
        }
        nose = profile[1]*d
        tail = profile.indices.filter { it % 2 == 1 }.maxOf { profile[it] } * d
        val smooth = !ground && kind in listOf(Porcelain, Nacelle, Seed, Filigree)
        shell.moveTo(50*d, nose)
        for (sign in 1 downTo -1 step 2) {
            fun point(x: Int, y: Int) = Offset(x.toFloat(), y.toFloat()).mirror(sign)
            val last = profile.size - 2
            for (k in 2..last step 2) {
                val i = if (sign > 0) k else last - k
                val p = point(profile[i], profile[i+1])
                if (smooth && k != last) {
                    val j = i + sign*2
                    val next = point(profile[j], profile[j+1])
                    shell.quadraticTo(p.x, p.y, (p.x+next.x)/2, (p.y+next.y)/2)
                } else shell.lineTo(p.x, p.y)
            }
            if (ground) {
                for (y in intArrayOf(22, 60)) for (i in 0..4) {
                    val a = point(24, y + i*5)
                    val b = point(32, y + i*5)
                    seams.moveTo(a.x,a.y)
                    seams.lineTo(b.x,b.y)
                }
            } else {
                seams.moveTo(50*d, 76*d)
                seams.lineTo((50 + sign*9)*d, 52*d)
                seams.lineTo((50 + sign*19)*d, 56*d)
            }
        }
        shell.close()
        canopy.moveTo(50*d, 19*d)
        canopy.lineTo((if (ground) 66 else 55)*d, 31*d)
        canopy.lineTo(50*d, 45*d)
        canopy.lineTo((if (ground) 34 else 45)*d, 31*d)
        canopy.close()
    }

    fun draw(scope: DrawScope, c: DeckColors, hull: Float?) = with(scope) {
        val ink = if (hull == null) c.inkDim else c.shieldInk(hull)
        if (hull != null) {
            drawPath(shell, lerp(c.track, c.ground, .32f))
            clipRect(top = tail - (tail - nose) * hull.coerceIn(0f, 1f)) { drawPath(shell, ink) }
            drawPath(seams, c.ground.copy(.74f), style = detail)
        }
        drawPath(shell, if (hull == null) ink else lerp(ink, c.ink, .44f), style = outline)
        drawPath(canopy, c.ground)
        drawPath(canopy, c.inkDim, style = detail)
    }

    fun marker(scope: DrawScope, ink: Color) = with(scope) { drawPath(shell, ink) }
}
