package app.controldeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.controldeck.model.*
import app.controldeck.style.*
import app.controldeck.text.LocalStrings

@Composable
internal fun Lights(lamps: List<Lamp>, modifier: Modifier) {
    val family = LocalDeckStyle.current.hero.bridge
    val str = LocalStrings.current
    val alerts = lamps.indexOfFirst { it.id == LampId.Proximity || it.id == LampId.Hit || it.id == LampId.Missile }
    if (family == Bridge.Combat && alerts in 2 until lamps.size) {
        Column(modifier, Arrangement.spacedBy(9.dp)) {
            Panel(Modifier.weight(alerts.toFloat()).fillMaxWidth(), str.status, padding = 10.dp) {
                lamps.take(alerts).forEach { Annunciator(it, Modifier.weight(1f).fillMaxWidth()) }
            }
            Panel(Modifier.weight((lamps.size - alerts).toFloat()).fillMaxWidth(), padding = 9.dp) {
                lamps.drop(alerts).forEach { Annunciator(it, Modifier.weight(1f).fillMaxWidth()) }
            }
        }
    } else {
        Panel(modifier, str.status) {
            lamps.forEach { Annunciator(it, Modifier.weight(1f).fillMaxWidth()) }
        }
    }
}

@Composable
private fun Annunciator(lamp: Lamp, modifier: Modifier) {
    val c = LocalDeckStyle.current.colors
    val str = LocalStrings.current
    val ink = c.level(lamp.level)
    val alert = lamp.level == LampLevel.Minor || lamp.level == LampLevel.Major
    val marker = when (lamp.level) {
        LampLevel.Nominal -> ""
        LampLevel.Off -> "–"
        LampLevel.Unknown -> "?"
        LampLevel.Minor -> "▲"
        LampLevel.Major -> "!"
    }
    val backing = modifier.padding(vertical = 1.dp).drawBehind {
        if (alert) {
            drawRect(ink.copy(.16f))
            drawRect(ink, size = Size(if (lamp.flashing) 5.dp.toPx() else 3.dp.toPx(),size.height))
        } else {
            drawLine(c.edge.copy(.26f),Offset(0f,size.height),Offset(size.width,size.height))
        }
    }.padding(horizontal = 5.dp)
    val nominal = lamp.level == LampLevel.Nominal
    Row(backing, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Box(Modifier.width(15.dp), Alignment.Center) {
            if (nominal) Spacer(Modifier.size(7.dp).background(ink, CircleShape))
            else DeckText(marker, size = 17.sp, color = ink, weight = FontWeight.Bold, align = TextAlign.Center)
        }
        FitText(str.lamp(lamp.id), Modifier.weight(1f), 18.sp, if (alert) c.ink else c.inkDim,
            font = DeckFonts.SofiaSemiCondensed, weight = if (alert) FontWeight.Bold else FontWeight.Medium)
        if (!nominal && lamp.level != LampLevel.Unknown) {
            DeckText(str.level(lamp.level), Modifier.padding(start = 3.dp), size = 14.sp, color = ink,
                font = DeckFonts.SofiaSemiCondensed)
        }
    }
}

private fun low(v: Float) = when {
    v < .1f -> LampLevel.Major
    v < .25f -> LampLevel.Minor
    else -> LampLevel.Nominal
}

@Composable
internal fun Reserves(ship: Flight, modifier: Modifier, compact: Boolean = false) {
    val str = LocalStrings.current
    Panel(modifier, if (compact) null else str.reserves, padding = 10.dp) {
        val row = Modifier.weight(1f).fillMaxWidth()
        LiveGauge(str.hydrogen, ship.hydrogen, row)
        LiveGauge(str.quantumFuel, ship.quantumFuel, row)
        val engaged by ship.flags.select { it?.boostEngaged == true }
        val critical by ship.flags.select { it?.boostCritical == true }
        LiveGauge(if (engaged) str.boostOn else str.boost, ship.boost, row, critical)
    }
}

@Composable
private fun LiveGauge(
    label: String, amount: State<Float?>, modifier: Modifier, critical: Boolean = false,
    reserve: Boolean = true,
) {
    val c = LocalDeckStyle.current.colors
    val str = LocalStrings.current
    val level = amount.select {
        when {
            it == null -> null
            critical -> LampLevel.Major
            reserve -> low(it)
            else -> LampLevel.Nominal
        }
    }.value ?: return
    val alert = level != LampLevel.Nominal
    val fill = if (alert) c.level(level) else c.accent
    val percent = amount.select { v -> v?.let { (if (alert) "! " else "") + str.percent(it) }.orEmpty() }
    Column(modifier, verticalArrangement = Arrangement.Center) {
        Row(Modifier.fillMaxWidth().height(22.dp), verticalAlignment = Alignment.CenterVertically) {
            FitText(label, Modifier.weight(1f), 16.sp, c.inkDim)
            LiveText(percent, Modifier.width(56.dp).fillMaxHeight(), if (alert) fill else c.ink, 18.sp, align = TextAlign.End)
        }
        Spacer(Modifier.height(3.dp))
        Meter(amount, fill, Modifier.fillMaxWidth().height(8.dp))
    }
}

@Composable
internal fun Fact(label: String, value: String, modifier: Modifier = Modifier, color: Color = LocalDeckStyle.current.colors.ink) {
    val c = LocalDeckStyle.current.colors
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        FitText(label,Modifier.weight(1f),16.sp,c.inkDim,font = DeckFonts.SofiaSemiCondensed)
        FitText(value,Modifier.weight(1f),19.sp,color,font = DeckFonts.Play,weight = FontWeight.Bold,align = TextAlign.End)
    }
}

@Composable
internal fun Metrics(ship: Flight, modifier: Modifier, tall: Boolean = false) {
    val str = LocalStrings.current
    val c = LocalDeckStyle.current.colors
    Panel(modifier, if (tall) str.flightData else null, padding = 10.dp) {
        val row = Modifier.weight(1f).fillMaxWidth()
        LiveFact(str.altitude, ship.altitude, row)
        LiveFact(str.aboveGround, ship.radarAltitude, row)
        LiveFact(str.verticalSpeed, ship.vertical, row)
        LiveFact(str.gForce, ship.force, row, c.accent)
    }
}

@Composable
private fun LiveFact(label: String, value: State<String?>, modifier: Modifier, color: Color = LocalDeckStyle.current.colors.ink) {
    if (!value.select { it != null }.value) return
    Row(modifier, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        FitText(label, Modifier.weight(.96f), 16.sp, LocalDeckStyle.current.colors.inkDim, font = DeckFonts.SofiaSemiCondensed)
        LiveText(value.select { it.orEmpty() }, Modifier.weight(1.04f).fillMaxHeight(), color, 19.sp, align = TextAlign.End)
    }
}

@Composable
internal fun QuantumPanel(ship: Flight, modifier: Modifier) {
    val str = LocalStrings.current
    val c = LocalDeckStyle.current.colors
    val q = ship.quantum
    val phase = ship.flags.select { it?.phase }.value ?: return
    val progress = q.select { it?.progress }
    val aligning = phase == QuantumPhase.Aligning
    val traveling = phase == QuantumPhase.Traveling
    val style = LocalDeckStyle.current
    Panel(modifier, padding = 12.dp) {
        if (!aligning && !traveling) {
            Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly) {
                FitText(str.quantumDrive, max = 17.sp, color = c.accent)
                FitText(str.quantum(phase), max = 21.sp)
            }
            return@Panel
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FitText(str.quantum(phase), Modifier.weight(1f), 20.sp, c.accent)
            if (traveling) {
                LiveText(progress.select { it?.let(str::percent).orEmpty() },
                    Modifier.size(76.dp, 26.dp), c.accent, 20.sp, align = TextAlign.End)
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(12.dp), Alignment.Bottom) {
            FitText(q.select { it?.origin }.value.orEmpty(), Modifier.weight(1f), 19.sp,
                lines = 2, font = DeckFonts.SofiaSemiCondensed)
            FitText(q.select { it?.destination }.value.orEmpty(), Modifier.weight(1f), 19.sp,
                lines = 2, font = DeckFonts.SofiaSemiCondensed, align = TextAlign.End)
        }
        Spacer(Modifier.fillMaxWidth().height(48.dp).graphicsLayer().drawWithCache {
            val d = 1.dp.toPx()
            val span = 36*d
            val start = Offset(span/2, size.height/2)
            val end = Offset(size.width - span/2, size.height/2)
            val plane = Airframe(style.hero, false, span)
            val ring = Stroke(2*d)
            onDrawBehind {
                drawLine(c.track, start, end, 5*d)
                repeat(19) {
                    val at = start + (end-start) * ((it+1)/20f)
                    drawCircle(c.inkDim, 1.35f*d, at)
                }
                drawCircle(c.panel, 6*d, start)
                drawCircle(c.inkDim, 6*d, start, style = ring)
                drawCircle(c.panel, 8*d, end)
                drawCircle(c.accent, 8*d, end, style = ring)
                drawCircle(c.accent, 3*d, end)
                // A missing starting sample never implies zero progress.
                if (!traveling) return@onDrawBehind
                val share = progress.value ?: return@onDrawBehind
                val at = start + (end-start) * share.coerceIn(0f,1f)
                drawLine(c.accent, start, at, 5*d)
                drawCircle(c.panel, span*.56f, at)
                rotate(90f, at) {
                    translate(at.x-span/2, at.y-span/2) { plane.marker(this, c.accent) }
                }
            }
        })
        if (aligning) {
            Row(Modifier.fillMaxWidth().height(55.dp), Arrangement.spacedBy(16.dp)) {
                LiveGauge(str.spooling, q.select { it?.spool }, Modifier.weight(1f), reserve = false)
                LiveGauge(str.calibration, q.select { it?.calibration }, Modifier.weight(1f), reserve = false)
            }
        } else {
            Row(Modifier.fillMaxWidth().height(55.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                val eta = q.select { it?.etaSeconds?.toInt() }
                if (eta.select { it != null }.value) {
                    Column(Modifier.weight(.85f)) {
                        FitText(str.timeLeft, max = 15.sp, color = c.inkDim)
                        LiveText(eta.select { it?.let { t -> str.clock(t.toFloat()) }.orEmpty() },
                            Modifier.fillMaxWidth().height(35.dp), c.accent, 30.sp, align = TextAlign.Start)
                    }
                }
                val meters = q.select { it?.distanceMeters }
                LiveText(meters.select { it?.let(str::distance).orEmpty() },
                    Modifier.weight(1.15f).fillMaxHeight(), c.ink, 23.sp, align = TextAlign.End)
            }
        }
    }
}
