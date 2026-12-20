package app.controldeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.controldeck.model.QuantumPhase
import app.controldeck.model.ShipKind
import app.controldeck.model.Threat
import app.controldeck.style.*
import app.controldeck.text.LocalStrings

@Composable
internal fun Hero(ship: Flight, modifier: Modifier, threats: List<Threat>) {
    val clock = LocalAssembly.current
    val s = LocalDeckStyle.current
    val str = LocalStrings.current
    val c = s.colors
    val count by ship.flags.select { it?.faceCount ?: 0 }
    val ground by ship.flags.select { it?.kind == ShipKind.Ground || it?.kind == ShipKind.Gravlev }
    val reported by ship.flags.select { it?.reported == true }
    val phase by ship.flags.select { it?.phase }
    val traveling = phase == QuantumPhase.Traveling
    val effects = LocalElectronics.current?.takeIf { threats.isEmpty() }
    val levels = remember(ship, count) { ship.faces.take(count).map { it.level } }
    val hull = ship.hull
    val hasHull by hull.select { it != null }
    val pocket = LocalForm.current.pocket
    val side = if (count == 4 && !pocket) 78.dp else 0.dp
    Box(modifier, contentAlignment = Alignment.Center) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(
            start = side,
            end = side,
            top = if (count > 0) 36.dp else 0.dp,
            bottom = if (count > 1) 36.dp else 0.dp,
        ), contentAlignment = Alignment.Center) {
            val span = minOf(maxWidth, maxHeight)
            val width = when (s.hero) {
                HeroKind.Orbit, HeroKind.Binnacle, HeroKind.Tool, HeroKind.Porcelain -> span * .54f
                HeroKind.Seed, HeroKind.Crystal, HeroKind.Filigree -> minOf(maxWidth * .45f, span * .65f)
                HeroKind.Visor -> minOf(maxWidth * .46f, maxHeight * .65f)
                else -> minOf(maxWidth * .60f, maxHeight * .74f)
            }
            val height = span * when (s.hero) {
                HeroKind.Visor -> if (maxWidth <= maxHeight) .54f else .57f
                HeroKind.Crystal, HeroKind.Seed, HeroKind.Filigree -> .60f
                HeroKind.Binnacle, HeroKind.Porcelain -> .56f
                HeroKind.Tool -> .59f
                HeroKind.Salvage -> .61f
                else -> .67f
            }
            val readouts = if (clock == null) Modifier else Modifier.graphicsLayer {
                alpha = clock.power.ease(.395f,.51f)
            }
            val slots = Modifier.width(span).height(height).then(readouts)
            val warp = effects?.warp?.takeIf { it.active }
            Box(Modifier.fillMaxSize().quantumSlip(warp), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().lockBezel(clock)) {
                    Instrument(s, Modifier.fillMaxSize(), levels) { clock?.shields ?: 1f }
                    DialLight(Modifier.matchParentSize())
                    QuantumDial(ship, effects, Modifier.matchParentSize())
                }
                // Match the type slots below so the ship tears with the glass, even
                // when the hull reading is absent. No text enters this display list.
                Column(slots, horizontalAlignment = Alignment.CenterHorizontally) {
                    if (reported) {
                        Spacer(Modifier.weight(1f))
                        Spacer(Modifier.weight(2.92f))
                        Spacer(Modifier.height(19.dp))
                    }
                    Box(Modifier.weight(4.28f).fillMaxWidth(), Alignment.Center) {
                        val icon = Modifier.fillMaxHeight().aspectRatio(1f)
                        if (effects != null && phase == QuantumPhase.Aligning) AirframeCharge(icon, ground, ship)
                        Spacer(icon.scanFrame(clock,s).graphicsLayer().drawWithCache {
                            val vehicle = Airframe(s.hero, ground, size.minDimension)
                            onDrawBehind { vehicle.draw(this, c, hull.value) }
                        })
                    }
                    if (hasHull) Spacer(Modifier.weight(1.15f))
                }
            }
            val speedWidth = if (traveling) maxOf(width, span * .62f) else width
            if (warp != null && reported) FigurePools(Modifier.matchParentSize(), height, speedWidth, hasHull)
            Column(slots, horizontalAlignment = Alignment.CenterHorizontally) {
                // Some seats identify the vehicle before any instrument sample is available.
                if (reported) {
                    LiveText(ship.heading, Modifier.weight(1f).width(width * .68f), c.accent, 23.sp, s.body)
                    val unit = if (traveling) str.kilometersPerSecond else str.metersPerSecond
                    LiveText(ship.speed, Modifier.weight(2.92f).width(speedWidth),
                        c.ink, 118.sp, s.display, speed = true)
                    Box(Modifier.height(19.dp).width(width), Alignment.Center) {
                        FitText("${str.speed}  ·  $unit", max = 16.sp, color = c.inkDim)
                    }
                }
                Box(Modifier.weight(4.28f).fillMaxWidth(), Alignment.Center) {
                    // Only the silhouette can sit behind an alarm. The weighted row owns the
                    // clearance to the speed units, hull and all four external face labels.
                    ThreatOverlay(threats, Modifier.widthIn(max = span * .76f))
                }
                if (hasHull) {
                    val ink by hull.select { v -> if (v != null && v < .5f) c.shieldInk(v) else c.ink }
                    val label = hull.select { v ->
                        v?.let { (if (it < .5f) "! " else "") + "${str.hull}  ${str.percent(it)}" }.orEmpty()
                    }
                    LiveText(label, Modifier.weight(1.15f).width(width * .68f), ink, 23.sp, DeckFonts.Play)
                }
            }
        }
        repeat(count) { i ->
            val anchor = when (i) {
                0 -> Alignment.TopCenter
                1 -> Alignment.BottomCenter
                2 -> if (pocket) Alignment.BottomStart else Alignment.CenterStart
                else -> if (pocket) Alignment.BottomEnd else Alignment.CenterEnd
            }
            val label = if (count == 1) str.shield else str.shieldFace(i)
            val face = Modifier.align(anchor).then(
                if (pocket) Modifier.fillMaxWidth(if (count == 4) .325f else .5f).height(31.dp) else Modifier)
            FaceLabel(label, ship.faces[i], i < 2 || pocket, if (clock == null) face else face.graphicsLayer {
                alpha = clock.power.ease(.41f,.49f)
            })
        }
    }
}

@Composable
private fun FaceLabel(label: String, face: Flight.Face, horizontal: Boolean, modifier: Modifier) {
    val s = LocalDeckStyle.current
    val c = s.colors
    val str = LocalStrings.current
    val value = face.level
    val falling = face.falling
    val color by value.select { it?.let(c::shieldInk) ?: c.inkDim }
    val percent = value.select { v ->
        v?.let {
            val mark = when {
                it <= .02f -> "× "
                falling.value -> "↓ "
                it < .5f -> "! "
                else -> ""
            }
            mark + str.percent(it)
        } ?: str.off
    }
    val backing = modifier.background(lerp(c.panel, color, if (color == c.accent) .115f else .21f), s.silhouette(.5f))
    if (horizontal) {
        if (LocalForm.current.pocket) Row(backing.padding(horizontal = 6.dp), Arrangement.spacedBy(3.dp), Alignment.CenterVertically) {
            FitText(label, Modifier.weight(1f), 15.sp, c.ink, font = DeckFonts.SofiaSemiCondensed)
            LiveText(percent, Modifier.weight(1.15f).fillMaxHeight(), color, 18.sp, align = TextAlign.End)
        } else Row(backing.size(180.dp, 35.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center) {
            DeckText(label, size = 17.sp, color = c.ink, weight = FontWeight.SemiBold)
            LiveText(percent, Modifier.width(87.dp).fillMaxHeight(), color, 24.sp)
        }
    } else {
        Column(backing.width(76.dp).padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            FitText(label, max = 17.sp, color = c.ink)
            LiveText(percent, Modifier.fillMaxWidth().height(30.dp), color, 23.sp)
        }
    }
}
