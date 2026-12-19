package app.controldeck.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import app.controldeck.model.QuantumPhase
import app.controldeck.style.*
import app.controldeck.style.HeroKind.*
import kotlin.math.abs

/** Slip a strip of the recorded instrument print. Never include its sibling readouts. */
internal fun Modifier.quantumSlip(lights: Electronics?): Modifier {
    val motion = lights?.warp ?: return this
    return graphicsLayer().drawWithContent {
        val slip = motion.slip
        if (slip == 0f) {
            drawContent()
            return@drawWithContent
        }
        val y = size.height * motion.lane
        val dy = size.minDimension * (.024f + .051f*abs(slip))
        clipRect(bottom = y) { this@drawWithContent.drawContent() }
        clipRect(top = y, bottom = y+dy) {
            translate(size.minDimension*.062f*slip) { this@drawWithContent.drawContent() }
        }
        clipRect(top = y+dy) { this@drawWithContent.drawContent() }
    }.graphicsLayer()
}

@Composable
internal fun AirframeEcho(modifier: Modifier, lights: Electronics, ground: Boolean, ship: Flight) {
    val style = LocalDeckStyle.current
    val motion = lights.warp
    val charging by ship.quantum.select {
        it?.phase == QuantumPhase.Idle || it?.phase == QuantumPhase.Aligning
    }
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
            if (charging) {
                val drive = ship.quantum.value ?: return@onDrawBehind
                bank(true,drive.spool.coerceIn(0f,1f),c.accent)
                bank(false,drive.calibration.coerceIn(0f,1f),c.secondary)
                return@onDrawBehind
            }
            val slip = motion.slip
            if (slip == 0f) return@onDrawBehind
            val x = size.width * slip * .13f
            val y = size.height * abs(slip) * .082f
            clipRect {
                translate(-x, y) { plane.marker(this, c.secondary.copy(.46f*abs(slip))) }
                translate(x*.55f, y*.42f) { plane.marker(this, c.ink.copy(.28f*abs(slip))) }
            }
        }
    })
}

@Composable
internal fun QuantumDial(ship: Flight, lights: Electronics?, modifier: Modifier) {
    val style = LocalDeckStyle.current
    val phase by ship.quantum.select { it?.phase }
    val motion = lights?.warp
    // The field never reads telemetry. ETA and the two phase transitions are sampled
    // by Electronics, so even a much faster stream of ship samples cannot drive it.
    if (motion != null && motion.active) Spacer(modifier.graphicsLayer().drawWithCache {
        val field = QuantumTunnel(Bezel(size, style.hero), style.colors)
        onDrawBehind {
            val t = motion.age
            if (t >= 0f) field.draw(drawContext.canvas.nativeCanvas, t, motion.flow, motion.brake,
                motion.collapse, motion.burst, motion.exiting, motion.power, motion.slip, motion.lane)
        }
    })

    val traveling = phase == QuantumPhase.Traveling
    if (!traveling && (lights == null || phase != QuantumPhase.Idle && phase != QuantumPhase.Aligning)) return
    // The journey has its own telemetry-rate layer, including with effects disabled.
    Spacer(modifier.graphicsLayer().drawWithCache {
        val b = Bezel(size, style.hero)
        val c = style.colors
        val ring = b.arc(1f, -90f)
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
            val drive = ship.quantum.value ?: return@onDrawBehind
            if (traveling) {
                val share = drive.progress
                drawPath(ring,c.track,style = band)
                if (share == null) {
                    // Equal islands all the way round have no leading end or implied percentage.
                    drawPath(standby,c.accent,alpha = .77f,style = band)
                } else light(0f,share.coerceIn(0f,1f),c.accent,false)
            } else {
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
