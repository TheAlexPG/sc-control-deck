package app.controldeck.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.controldeck.model.Threat
import app.controldeck.model.ThreatKind
import app.controldeck.model.ThreatKind.*
import app.controldeck.style.*
import app.controldeck.text.LocalStrings
import app.controldeck.text.Strings

private fun DeckColors.alarm(kind: ThreatKind) = when (kind) {
    Missile -> warning
    Collision -> caution
    HullCritical -> lerp(warning, ink, .22f)
    Hit -> lerp(warning, caution, .52f)
    ShieldDown -> lerp(caution, ink, .27f)
}

private fun Threat.caption(str: Strings, short: Boolean): String {
    val word = str.threat(kind)
    val side = face?.takeIf { it in 0..3 } ?: return word
    return word + " · " + if (short) str.shieldFaceShort(side) else str.shieldFace(side)
}

@Composable
internal fun AlarmRims(threats: List<Threat>) {
    val style = LocalDeckStyle.current
    threats.firstOrNull { it.kind != Hit }?.let { AlarmRim(it, style) }
    threats.firstOrNull { it.kind == Hit }?.let { AlarmRim(it, style) }
}

/** Draw-only. The tracker holds one Hit for 1.2 s after the last impact. Keep its final
 * bearing through the fade, and reverse that fade in place if another blow arrives. */
@Composable
internal fun ThreatOverlay(threats: List<Threat>, modifier: Modifier) {
    val active = threats.take(3)
    val hit = active.firstOrNull { it.kind == Hit }
    var lastHit by remember { mutableStateOf<Threat?>(null) }
    val opacity = remember { Animatable(if (hit != null) 1f else 0f) }
    LaunchedEffect(hit) {
        if (hit != null) {
            lastHit = hit
            opacity.animateTo(1f, tween(65))
        } else if (lastHit != null) {
            opacity.animateTo(0f, tween(230))
            lastHit = null
        }
    }
    val fading = lastHit
    if (active.isEmpty() && fading == null) return
    // Active threats are already in priority order. A fading hit never displaces a live alarm.
    val windows = if (hit == null && fading != null && active.size < 3)
        (active + fading).sortedBy { it.kind } else active

    BoxWithConstraints(modifier.width(396.dp).heightIn(max = 108.dp), contentAlignment = Alignment.Center) {
        val width = maxWidth
        val lower = if (windows.size > 1) minOf(36.dp, maxHeight * .37f) else 0.dp
        val upper = minOf(70.dp, maxHeight - lower - if (lower > 0.dp) 3.dp else 0.dp)
        fun Modifier.fade(threat: Threat) =
            if (threat.kind == Hit) graphicsLayer { alpha = opacity.value } else this

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val first = windows.first()
            AlarmWindow(first, Modifier.fillMaxWidth().height(upper).fade(first), primary = true, width = width)
            if (windows.size > 1) {
                val rowWidth = width * if (windows.size == 2) .78f else .98f
                val cellWidth = if (windows.size == 2) rowWidth else (rowWidth - 4.dp) / 2
                Row(Modifier.width(rowWidth).height(lower),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (other in windows.drop(1)) {
                        AlarmWindow(other, Modifier.weight(1f).fillMaxHeight().fade(other), primary = false, width = cellWidth)
                    }
                }
            }
        }
    }
}

@Composable
private fun AlarmWindow(threat: Threat, modifier: Modifier, primary: Boolean, width: Dp) {
    val style = LocalDeckStyle.current
    val str = LocalStrings.current
    val c = style.colors
    val ink = c.alarm(threat.kind)
    val shape = style.silhouette(if (primary) .78f else .36f)
    val side = threat.face?.takeIf { it in 0..3 }
    val compact = width < if (primary) 340.dp else 190.dp
    val inset = if (!primary) 4.dp else if (compact) 10.dp else 13.dp
    val gap = if (!primary) 2.dp else if (compact) 6.dp else 10.dp
    val symbol = when {
        primary -> if (compact) 36.dp else 56.dp
        else -> if (compact) 16.dp else 28.dp
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        // Use the maker's cached metalwork and glass. Only the backing is translucent.
        if (primary) {
            Spacer(Modifier.matchParentSize().graphicsLayer(alpha = .74f, shape = shape, clip = true)
                .surface(style, Surface.Key))
        } else {
            Spacer(Modifier.matchParentSize().background(c.ground.copy(.78f), shape))
        }
        Row(Modifier.matchParentSize().border(if (primary) 2.5.dp else 1.5.dp, ink, shape)
            .padding(horizontal = inset, vertical = if (primary) 5.dp else 2.dp),
            horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically) {
            AlarmSymbol(threat.kind, ink, Modifier.sizeIn(maxWidth = symbol, maxHeight = symbol).aspectRatio(1f))
            if (primary) {
                val condensed = threat.kind == HullCritical || (compact && threat.kind == ShieldDown)
                FitText(str.threat(threat.kind).uppercase(str.locale), Modifier.weight(1f, fill = false),
                    max = if (threat.kind == Missile) 52.sp else 42.sp, color = ink, weight = FontWeight.Bold,
                    font = if (condensed) DeckFonts.SofiaSemiCondensed else style.display)
                if (side != null) {
                    Spacer(Modifier.width(2.dp).fillMaxHeight(.6f).background(ink.copy(.65f)))
                    FitText(str.shieldFace(side), Modifier.widthIn(max = if (compact) 50.dp else 80.dp),
                        max = 22.sp, weight = FontWeight.Bold, font = DeckFonts.SofiaSemiCondensed)
                }
            } else {
                FitText(threat.caption(str, short = width < 134.dp), Modifier.weight(1f, fill = false), max = 20.sp,
                    color = ink, weight = FontWeight.Bold,
                    font = if (compact) DeckFonts.SofiaExtraCondensed else DeckFonts.SofiaSemiCondensed)
            }
        }
    }
}

@Composable
private fun AlarmRim(threat: Threat, style: DeckStyle) {
    val kind = threat.kind
    val hit = kind == Hit
    val color = style.colors.alarm(kind)
    val strength = remember(kind) { Animatable(1f) }
    // One impulse per held hit. A changing bearing redirects the blow without restarting a flash.
    LaunchedEffect(kind) {
        if (hit) strength.animateTo(.26f, tween(420))
    }
    val face = if (hit) threat.face else null
    Spacer(Modifier.fillMaxSize().graphicsLayer {
        alpha = strength.value
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }.drawWithCache {
        val d = 1.dp.toPx()
        val w = size.width
        val h = size.height
        val edge = Brush.verticalGradient(
            0f to color, .42f to color.copy(.72f), 1f to color.copy(.08f), endY = 14*d,
        )
        val core = lerp(color, style.colors.ink, .32f)
        val line = if (hit) 3.4f*d else 1.8f*d
        val trim = style.colors.copy(accent = core, secondary = color)
        val rails = obtainGraphicsLayer()
        rails.record {
            for (i in 0..3) {
                if (face != null && face in 0..3 && i != face) continue
                val length = if (i < 2) w else h
                val corner = when (i) {
                    0 -> Offset.Zero
                    1 -> Offset(w,h)
                    2 -> Offset(0f,h)
                    else -> Offset(w,0f)
                }
                val angle = when (i) { 0 -> 0f; 1 -> 180f; 2 -> -90f; else -> 90f }
                // Stay entirely inside the gutters, even at maximum impact.
                val depth = when (i) { 0 -> 8*d; 1 -> 12*d; else -> 15*d }
                rotate(angle, corner) {
                    translate(corner.x, corner.y) {
                        clipRect(0f,0f,length,depth) {
                            drawRect(edge, size = Size(length,depth))
                            drawRect(core, size = Size(length,line))
                            drawLine(color, Offset(0f,depth-d), Offset(length,depth-d), d)
                            val span = length * if (kind == Missile) .86f else .64f
                            translate((length-span)/2, (depth-7*d)/2) {
                                lip(style.hero, trim, color, span, d, false)
                            }
                        }
                    }
                }
            }
        }
        onDrawBehind { drawLayer(rails) }
    })
}

@Composable
private fun AlarmSymbol(kind: ThreatKind, ink: Color, modifier: Modifier) {
    Spacer(modifier.drawWithCache {
        val d = size.minDimension / 48
        val mark = Path()
        fun line(vararg points: Int) {
            mark.moveTo(points[0]*d, points[1]*d)
            for (i in 2 until points.size step 2) mark.lineTo(points[i]*d, points[i+1]*d)
        }
        val solid = Path()
        when (kind) {
            Missile -> {
                // A diving projectile inside two open tracking brackets, with twin exhaust trails.
                line(4,17, 4,5, 16,5)
                line(32,43, 44,43, 44,31)
                line(26,12, 34,4)
                line(36,22, 44,14)
                solid.moveTo(5*d,43*d)
                for ((x,y) in listOf(10 to 30, 20 to 20, 15 to 19, 20 to 14, 27 to 14,
                    33 to 8, 40 to 15, 34 to 21, 34 to 28, 29 to 33, 28 to 28, 18 to 38)) {
                    solid.lineTo(x*d, y*d)
                }
                solid.close()
            }
            Collision -> {
                line(3,39, 14,24, 24,34, 33,20, 45,39, 3,39)
                line(24,4, 24,23)
                line(16,15, 24,23, 32,15)
            }
            HullCritical -> {
                line(17,39, 6,33, 15,15, 24,4, 30,12)
                line(33,17, 42,33, 23,43)
                line(31,4, 18,25, 29,23, 16,44)
            }
            Hit -> {
                line(3,24, 14,24, 7,10, 21,17, 25,3, 30,18, 43,11, 35,24, 45,30,
                    31,31, 28,44, 20,33, 6,39, 14,28, 3,24)
            }
            ShieldDown -> {
                line(28,6, 24,4, 6,10, 8,26, 14,35)
                line(35,8, 42,10, 40,26, 34,36, 24,43, 20,40)
                line(8,43, 40,4)
            }
        }
        val stroke = Stroke(3*d, join = StrokeJoin.Round, cap = StrokeCap.Round)
        onDrawBehind {
            drawPath(solid, ink)
            drawPath(mark, ink, style = stroke)
        }
    })
}
