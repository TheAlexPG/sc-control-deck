package app.controldeck.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.controldeck.model.QuantumPhase
import app.controldeck.style.*
import app.controldeck.style.HeroKind.*
import kotlin.math.abs

/** A fault replays one recorded layer, including the bezel, journey, glass and ship.
 * The readouts and alarms are siblings. Only the torn strip needs colour buffers. */
internal fun Modifier.quantumSlip(motion: QuantumMotion?): Modifier {
    if (motion == null) return this
    return graphicsLayer().drawWithCache {
        fun channel(r: Float, gb: Float) = Paint().apply {
            colorFilter = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
                r,0f,0f,0f,0f, 0f,gb,0f,0f,0f, 0f,0f,gb,0f,0f, 0f,0f,0f,1f,0f
            )))
        }
        val red = channel(1f,0f)
        val cyan = channel(0f,1f).apply { blendMode = BlendMode.Plus }
        val whole = Rect(Offset.Zero, size)
        onDrawWithContent {
            val slip = motion.slip
            if (slip == 0f) {
                drawContent()
                return@onDrawWithContent
            }
            val y = size.height * motion.lane
            val d = size.minDimension
            val bottom = y + d*(.028f + .082f*abs(slip))
            val shift = d*.105f*slip
            clipRect(bottom = y) { this@onDrawWithContent.drawContent() }
            clipRect(top = y, bottom = bottom) {
                val canvas = drawContext.canvas
                canvas.saveLayer(whole,red)
                translate(shift*1.22f) { this@onDrawWithContent.drawContent() }
                canvas.restore()
                canvas.saveLayer(whole,cyan)
                translate(shift*.78f) { this@onDrawWithContent.drawContent() }
                canvas.restore()
            }
            val seam = bottom + d*.014f
            clipRect(top = bottom, bottom = seam) {
                translate(-shift*.55f) { this@onDrawWithContent.drawContent() }
            }
            clipRect(top = seam) { this@onDrawWithContent.drawContent() }
        }
    }.graphicsLayer()
}

@Composable
internal fun AirframeCharge(modifier: Modifier, ground: Boolean, ship: Flight) {
    val style = LocalDeckStyle.current
    Spacer(modifier.graphicsLayer().drawWithCache {
        val plane = Airframe(style.hero, ground, size.minDimension)
        val c = style.colors
        fun DrawScope.bank(left: Boolean, value: Float, color: Color) {
            if (value <= 0f) return
            clipRect(left = if (left) 0f else center.x, right = if (left) center.x else size.width,
                top = size.height*(1f-value)) {
                scale(1.22f) { plane.marker(this,color.copy(.10f)) }
                scale(1.12f) { plane.marker(this,color.copy(.26f)) }
                scale(1.06f) { plane.marker(this,color.copy(.59f)) }
            }
        }
        onDrawBehind {
            val drive = ship.quantum.value ?: return@onDrawBehind
            bank(true,drive.spool.coerceIn(0f,1f),c.accent)
            bank(false,drive.calibration.coerceIn(0f,1f),c.secondary)
        }
    })
}

/** Stationary glass behind the four text slots, outside even a major colour split. */
@Composable
internal fun FigurePools(modifier: Modifier, height: Dp, speedWidth: Dp, hasHull: Boolean) {
    val style = LocalDeckStyle.current
    Spacer(modifier.graphicsLayer().drawWithCache {
        val aperture = Bezel(size,style.hero).arc(.936f)
        val base = if (style.hero == Porcelain) style.colors.panel else style.colors.ground
        val top = (size.height-height.toPx())/2
        val units = 19.dp.toPx()
        val row = (height.toPx()-units)/(if (hasHull) 9.35f else 8.2f)
        val span = size.minDimension
        val ink = Brush.radialGradient(0f to base, .7f to base, 1f to base.copy(alpha = 0f),
            center = Offset.Zero, radius = 1f)
        fun DrawScope.pool(y: Float, width: Float, h: Float) {
            translate(center.x,y) {
                scale(width*.61f,h*.83f,Offset.Zero) { drawCircle(ink,1f,Offset.Zero) }
            }
        }
        onDrawBehind {
            clipPath(aperture) {
                pool(top+.5f*row,span*.39f,row)
                pool(top+2.46f*row,speedWidth.toPx(),2.92f*row)
                pool(top+3.92f*row+units/2,span*.34f,units)
                if (hasHull) pool(top+height.toPx()-.575f*row,span*.39f,1.15f*row)
            }
        }
    })
}

// Remember the last set through cooldown and subsequent jumps. The outer layer
// records the aperture once. Only the inner layer subscribes to the 25 Hz clock.
private fun tunnelLayer(style: DeckStyle, motion: QuantumMotion): Modifier {
    var lastSize = Size.Zero
    var cached: QuantumTunnel? = null
    fun field(size: Size): QuantumTunnel {
        if (lastSize != size) {
            cached = QuantumTunnel(Bezel(size, style.hero), style.colors)
            lastSize = size
        }
        return requireNotNull(cached)
    }
    return Modifier.graphicsLayer().drawWithCache {
        if (size.isEmpty()) return@drawWithCache onDrawBehind {}
        val clip = field(size).aperture
        onDrawWithContent {
            clipPath(clip) { this@onDrawWithContent.drawContent() }
        }
    }.graphicsLayer().drawWithCache {
        if (size.isEmpty()) return@drawWithCache onDrawBehind {}
        val tunnel = field(size)
        onDrawBehind {
            val t = motion.age
            if (t >= 0f) tunnel.draw(drawContext.canvas, t, motion.flow, motion.brake,
                motion.collapse, motion.burst, motion.exiting, motion.power)
        }
    }
}

@Composable
internal fun QuantumDial(ship: Flight, lights: Electronics?, modifier: Modifier) {
    val style = LocalDeckStyle.current
    val phase by ship.flags.select { it?.phase }
    val motion = lights?.warp
    if (motion != null) {
        val layer = remember(style, motion) { tunnelLayer(style, motion) }
        if (motion.active) Spacer(modifier.then(layer))
    }

    val traveling = phase == QuantumPhase.Traveling
    if (!traveling && (lights == null || phase != QuantumPhase.Aligning)) return
    val progress = ship.quantum.select { it?.progress }
    // The journey has its own telemetry-rate layer, including with effects disabled.
    Spacer(modifier.graphicsLayer().drawWithCache {
        val b = Bezel(size, style.hero)
        val c = style.colors
        val ring = b.shieldTrack(0, 1)
        val measure = PathMeasure().apply { setPath(ring, true) }
        val length = measure.length
        val segment = Path()
        val width = b.shieldWidth.coerceAtLeast(b.unit*.047f)
        val band = Stroke(width, join = StrokeJoin.Round)
        val halo = Stroke(width*1.9f, join = StrokeJoin.Round)
        val thread = Stroke(width*.19f)
        val stepped = when (b.kind) {
            Salvage, Jaws -> 12
            Carrier, Tool, Cargo -> 18
            Armour, Crystal, Visor -> 8
            else -> 0
        }
        val jewels = b.kind == Seed || b.kind == Filigree
        val standby = Path().apply {
            for (i in 0 until 12) measure.getSegment(length*(i+.22f)/12, length*(i+.78f)/12, this, true)
        }

        fun DrawScope.light(from: Float, to: Float, ink: Color, charge: Boolean) {
            if (to <= from) return
            segment.rewind()
            val divisions = if (charge) stepped*2 else 0
            if (divisions == 0) measure.getSegment(from*length,to*length,segment,true)
            else for (i in 0 until divisions) {
                val a = maxOf(from,i.toFloat()/divisions)
                val z = minOf(to,(i+.84f)/divisions)
                if (a < z) measure.getSegment(a*length,z*length,segment,true)
            }
            drawPath(segment,ink,alpha = .20f,style = halo)
            drawPath(segment,ink,style = band)
            drawPath(segment,c.ink,alpha = .6f,style = thread)
            val tip = measure.getPosition(length * if (charge && from < .5f) from else to)
            drawCircle(ink,width*1.36f,tip,alpha = .24f)
            drawCircle(ink,width*.83f,tip)
            drawCircle(c.ink,width*.37f,tip)
        }

        onDrawBehind {
            if (traveling) {
                val share = progress.value
                drawPath(ring,c.track,style = band)
                if (share == null) {
                    // Equal islands all the way round have no leading end or implied percentage.
                    drawPath(standby,c.accent,alpha = .77f,style = band)
                } else light(0f,share.coerceIn(0f,1f),c.accent,false)
            } else {
                val drive = ship.quantum.value ?: return@onDrawBehind
                val a = drive.spool.coerceIn(0f,1f)
                val z = drive.calibration.coerceIn(0f,1f)
                if (a == 0f && z == 0f) return@onDrawBehind
                // Two independent banks rise from the keel and lock together at the nose.
                light(.5f,.5f+.5f*a,c.accent,true)
                light(.5f-.5f*z,.5f,c.secondary,true)
                if (jewels) for (i in 1..12) {
                    val f = i/12f
                    if (f <= a) drawCircle(c.secondary,width*.64f,measure.getPosition(length*(.5f+.5f*f)))
                    if (f <= z) drawCircle(c.accent,width*.64f,measure.getPosition(length*(.5f-.5f*f)))
                }
                if (a >= .999f && z >= .999f) {
                    val tip = b.at(0f,-1f)
                    drawCircle(c.accent,width*2.2f,tip,alpha = .24f)
                    drawCircle(c.ink,width*.94f,tip)
                }
            }
        }
    })
}
