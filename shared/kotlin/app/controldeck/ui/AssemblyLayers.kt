package app.controldeck.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import app.controldeck.style.Bridge
import app.controldeck.style.DeckStyle
import app.controldeck.style.HeroKind.*
import kotlin.math.*

/** Clip a single recorded deck. The moving edge is the only paint above it. */
internal fun Modifier.entrance(clock: DeckMotion, style: DeckStyle): Modifier {
    val wipe = clock.passage == Passage.Board || clock.passage == Passage.Material
    val layer = graphicsLayer {
        val p = clock.cover
        // An invisible incoming screen must not steal a press on the outgoing one.
        translationX = if (p == 0f) size.width * 2 else 0f
        alpha = if (wipe && p > 0f) 1f else p
    }
    if (!wipe) return layer
    return layer.drawWithCache {
        val c = style.colors
        val edge = Path()
        val line = Stroke(2.dp.toPx(), join = StrokeJoin.Round)
        val halo = Stroke(10.dp.toPx(), join = StrokeJoin.Round)
        val w = size.width
        val h = size.height
        val radius = hypot(w,h) * .5f
        val kind = style.hero
        // Precompute a four-lobed seed or a twelve-petal scallop, including troughs.
        val lobes = if (kind == Seed) 4 else 12
        val depth = if (kind == Seed) .24f else .075f
        val petals = if (kind == Seed || kind == Filigree) Array(144) {
            val a = it * 2 * PI / 144
            val r = radius * (1f + depth * (1f + cos(a * lobes).toFloat()))
            Offset(cos(a).toFloat(), sin(a).toFloat()) * r
        } else emptyArray()
        onDrawWithContent {
            val p = clock.cover
            if (p >= 1f) {
                drawContent()
                return@onDrawWithContent
            }
            if (p <= 0f) return@onDrawWithContent
            edge.rewind()
            when (kind) {
                Orbit, Porcelain, Binnacle, Tool -> edge.addOval(Rect(center, radius * p))
                Seed, Filigree -> {
                    petals.forEachIndexed { i, ray ->
                        val point = center + ray * p
                        if (i == 0) edge.moveTo(point.x,point.y) else edge.lineTo(point.x,point.y)
                    }
                }
                Crystal -> {
                    val r = (w + h) * .5f * p
                    edge.moveTo(center.x,center.y-r)
                    edge.lineTo(center.x+r,center.y)
                    edge.lineTo(center.x,center.y+r)
                    edge.lineTo(center.x-r,center.y)
                }
                Armour, Jaws, Nacelle -> {
                    val cut = w * (if (kind == Nacelle) .13f else .055f)
                    val x = (w * .5f + cut) * p
                    for (side in 0..1) {
                        val sign = if (side == 0) 1 else -1
                        val end = center.x + sign * x
                        val inset = center.x + sign * max(0f, x-cut)
                        if (side == 0) edge.moveTo(inset,0f) else edge.lineTo(inset,h)
                        edge.lineTo(end, h * (.5f - sign * .24f))
                        edge.lineTo(end, h * (.5f + sign * .24f))
                        edge.lineTo(inset, if (side == 0) h else 0f)
                    }
                }
                Carrier, Cargo -> {
                    val y = if (kind == Carrier) h * p else h * (1f-p)
                    val base = if (kind == Carrier) -16f else h+16f
                    edge.addRect(Rect(-16f,min(base,y),w+16f,max(base,y)))
                }
                Salvage, Visor -> {
                    val lean = w * (if (kind == Visor) .32f else .07f)
                    val x = (w + lean) * p
                    edge.moveTo(-16f,-16f)
                    edge.lineTo(x,-16f)
                    edge.lineTo(x-lean,h+16f)
                    edge.lineTo(-16f,h+16f)
                }
            }
            edge.close()
            clipPath(edge) { this@onDrawWithContent.drawContent() }
            val intensity = (1f-p).ramp(0f,.13f)
            drawPath(edge,c.accent,alpha = .19f*intensity,style = halo)
            drawPath(edge,if (kind == Porcelain || kind == Filigree) c.secondary else c.accent,
                alpha = .93f*intensity,style = line)
        }
    }.graphicsLayer()
}

/** Only the display list moves. The two halves reuse the same recorded bezel. */
internal fun Modifier.lockBezel(clock: DeckMotion?): Modifier {
    if (clock == null) return this
    val kind = clock.kind
    val split = kind == Armour || kind == Jaws || kind == Carrier || kind == Cargo
    val layer = graphicsLayer {
        val p = clock.bezel
        val travel = 1f-p
        alpha = p.ramp(0f,.52f)
        when (kind) {
            Porcelain -> {
                transformOrigin = TransformOrigin(.5f,.93f)
                cameraDistance = size.height * 3f
                rotationX = 78f * travel
                rotationZ = -8f * travel
            }
            Orbit, Binnacle, Tool -> {
                rotationZ = travel * when (kind) { Orbit -> -48f; Binnacle -> 33f; else -> -18f }
                scaleX = .78f + .22f*p
                scaleY = scaleX
            }
            Seed, Filigree -> {
                scaleX = if (kind == Seed) .17f + .83f*p else .42f + .58f*p
                scaleY = if (kind == Seed) .36f + .64f*p else .08f + .92f*p
                rotationZ = (if (kind == Seed) -15f else 12f) * travel
            }
            Nacelle -> {
                scaleX = .36f + .64f*p
                translationY = size.height * .11f * travel
            }
            Visor, Crystal -> {
                scaleY = .04f + .96f*p
                scaleX = 1f + .16f*travel
                rotationZ = if (kind == Crystal) -24f*travel else 0f
            }
            Salvage -> {
                translationY = -size.height * .075f * travel
                rotationZ = 2.5f * travel
                // One failed strike, then a steady catch. Only the bezel loses power.
                alpha *= 1f - .56f * (p.ease(.26f,.45f) - p.ease(.45f,.75f))
            }
            else -> Unit
        }
    }
    if (!split) return layer
    return layer.drawWithCache {
        val sideways = kind == Armour || kind == Cargo
        val throwDistance = if (kind == Jaws || kind == Armour) .38f else .21f
        onDrawWithContent {
            val p = clock.bezel
            if (p >= 1f) drawContent() else for (side in 0..1) {
                val sign = if (side == 0) -1 else 1
                val travel = (1f-p) * sign * throwDistance
                val x = if (sideways) size.width * travel else 0f
                val y = if (sideways) 0f else size.height * travel
                translate(x,y) {
                    clipRect(
                        left = if (sideways && side == 1) center.x else 0f,
                        right = if (sideways && side == 0) center.x else size.width,
                        top = if (!sideways && side == 1) center.y else 0f,
                        bottom = if (!sideways && side == 0) center.y else size.height,
                    ) { this@onDrawWithContent.drawContent() }
                }
            }
        }
    }.graphicsLayer()
}

internal fun Modifier.scanFrame(clock: DeckMotion?, style: DeckStyle): Modifier {
    if (clock == null) return this
    return graphicsLayer().drawWithCache {
        val width = 2.dp.toPx()
        val beam = Brush.horizontalGradient(listOf(Color.Transparent, style.colors.accent,
            style.colors.ink, style.colors.accent, Color.Transparent))
        val up = style.hero == Seed || style.hero == Cargo || style.hero == Nacelle
        onDrawWithContent {
            val p = clock.scan
            if (p >= 1f) drawContent() else if (p > 0f) {
                val y = size.height * if (up) 1f-p else p
                clipRect(top = if (up) y else 0f, bottom = if (up) size.height else y) {
                    this@onDrawWithContent.drawContent()
                }
                drawLine(beam,Offset(0f,y),Offset(size.width,y),width)
            }
        }
    }
}

internal fun Modifier.arrive(clock: DeckMotion?, slot: Int): Modifier {
    if (clock == null) return this
    return graphicsLayer {
        val start = .555f + slot * .041f
        val p = clock.power.ease(start,start + .15f)
        alpha = p
        val sign = if (slot == 0) -1 else 1
        when (clock.kind.bridge) {
            Bridge.Atrium -> {
                scaleX = .72f + .28f*p
                scaleY = .84f + .16f*p
                transformOrigin = TransformOrigin(if (slot == 0) 1f else 0f,.5f)
            }
            Bridge.Freight -> translationY = size.height * .18f * (1-p)
            Bridge.Workshop -> translationY = sign * 26.dp.toPx() * (1-p)
            else -> translationX = sign * size.width * (1-p) * when (clock.kind) {
                Armour, Carrier -> .42f
                Visor, Binnacle -> .32f
                else -> .15f
            }
        }
    }
}

internal fun Modifier.ignite(clock: DeckMotion?, position: Float): Modifier {
    if (clock == null) return this
    return graphicsLayer {
        val p = clock.key(position)
        alpha = p
        translationY = if (p == 0f) size.height * 2 else (1f-p)*12.dp.toPx()
    }
}
