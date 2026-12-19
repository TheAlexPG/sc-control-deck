package app.controldeck.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.controldeck.model.*
import app.controldeck.style.*
import app.controldeck.style.HeroKind.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.*

private enum class Event { Quiet, Board, Spool, Transit, Arrive, Afterglow, Impact, Boost, Failing }

private data class Signal(
    val ship: String?, val drive: QuantumPhase?, val alarm: Threat?, val boost: Boolean,
    val landed: Boolean, val failing: Boolean,
)

private fun DeckState.signal(): Signal {
    val live = ship.takeIf { link == LinkPhase.Live || link == LinkPhase.Demo }
    val alarm = threats.firstOrNull()
    return Signal(live?.className, live?.quantum?.phase,
        if (alarm?.face != null && live?.shieldFaces?.size == 1) alarm.copy(face = null) else alarm,
        live?.boostEngaged == true, live?.landed == true, (live?.hull ?: 1f) < .5f)
}

/** Only draw nodes subscribe to the light waveform. The relay has its own
 * small layer so there is no per-frame work on the panels or dial at rest. */
@Stable
internal class Electronics(
    private val style: DeckStyle, private val frame: State<DeckState>, private val assembly: State<DeckMotion?>,
) {
    private val kind = style.hero
    private val tired = kind == Salvage || kind == Tool
    private val steady = kind == Porcelain || kind == Nacelle
    private var event by mutableStateOf(Event.Quiet)
    private var time by mutableFloatStateOf(0f)
    private var samples by mutableStateOf(FloatArray(96))
    private val ignition = FloatArray(96)
    private var sampledPower = -1f
    private var spare = FloatArray(96)
    private var face: Int? = null
    private var charge = 0f
    private var progress = 0f
    val warp = QuantumMotion(kind)
    var relay by mutableFloatStateOf(0f)
        private set

    suspend fun run() {
        var last: Signal? = null
        var driveAt = -10000L
        var hitAt = -10000L
        var boostAt = -10000L
        var arrival = false
        snapshotFlow { frame.value.signal() }.collectLatest { now ->
            val previous = last
            last = now
            val start = SystemClock.elapsedRealtime()
            val changed = now.ship != previous?.ship
            if (changed || previous?.drive != now.drive) {
                driveAt = start
                arrival = !changed && previous?.alarm == null && previous?.drive == QuantumPhase.Traveling &&
                    (now.drive == QuantumPhase.Cooldown || now.drive == QuantumPhase.Idle || now.drive == QuantumPhase.Off)
                if (now.drive == QuantumPhase.Traveling) {
                    warp.begin(!changed && previous?.drive == QuantumPhase.Aligning && previous.alarm == null)
                }
            }
            if (now.alarm != null) arrival = false
            if (now.alarm?.kind == ThreatKind.Hit && previous?.alarm?.kind != ThreatKind.Hit) hitAt = start
            if (now.boost && previous?.boost != true) boostAt = start
            face = now.alarm?.face
            relay = 0f
            while (true) {
                val tick = SystemClock.elapsedRealtime()
                val mode = when {
                    now.ship == null -> Event.Quiet
                    now.alarm?.kind == ThreatKind.Hit && tick-hitAt < 370 -> Event.Impact
                    now.alarm != null -> Event.Quiet
                    now.drive == QuantumPhase.Traveling -> Event.Transit
                    arrival && tick-driveAt < 920 -> Event.Arrive
                    arrival && now.drive == QuantumPhase.Cooldown && tick-driveAt < 3000 -> Event.Afterglow
                    now.drive == QuantumPhase.Aligning -> Event.Spool
                    now.boost && !now.landed && tick-boostAt < 700 -> Event.Boost
                    now.failing -> Event.Failing
                    else -> Event.Quiet
                }
                event = mode
                if (mode != Event.Transit && mode != Event.Arrive && mode != Event.Afterglow) warp.stop()
                if (mode == Event.Quiet) {
                    if (now.alarm != null || now.ship == null) return@collectLatest
                    delay(when {
                        steady -> 14000L
                        tired -> 2300L
                        else -> 5600L
                    } + if (now.landed) 2100L else 0L)
                    for (i in 1..14) {
                        val glow = sin(PI*i/14).toFloat()
                        relay = when {
                            tired -> glow * if (i in 5..7) .16f else .98f
                            steady -> glow * .24f
                            else -> glow * .66f
                        }
                        delay(84)
                    }
                    relay = 0f
                } else {
                    val state = frame.value
                    val drive = state.ship?.quantum
                    charge = drive?.spool?.coerceIn(0f,1f) ?: 0f
                    progress = drive?.progress?.coerceIn(0f,1f) ?: 0f
                    val since = when (mode) {
                        Event.Transit, Event.Arrive, Event.Afterglow, Event.Spool -> driveAt
                        Event.Boost -> boostAt
                        Event.Impact -> hitAt
                        else -> start
                    }
                    val elapsed = (tick-since) * .001f
                    if (mode == Event.Transit || mode == Event.Arrive || mode == Event.Afterglow) {
                        warp.advance(elapsed, mode != Event.Transit, drive, state.link == LinkPhase.Demo)
                        if (mode == Event.Afterglow) {
                            delay(84)
                            continue
                        }
                    }
                    // Reuse the same waveform across all rails, caps and the instrument.
                    for (i in spare.indices) spare[i] = sample(mode, elapsed, i.toFloat()/spare.size)
                    val old = samples
                    samples = spare
                    spare = old
                    time = elapsed
                    delay(if (mode == Event.Failing) 96 else 42)
                }
            }
        }
    }

    // Local phase around the perimeter. Light has no connection to shield fill.
    fun intensity(u: Float): Float {
        val clock = assembly.value
        val wave = if (clock == null) samples else {
            val power = clock.light
            if (sampledPower != power) {
                for (i in ignition.indices) ignition[i] = sample(Event.Board, power, i.toFloat()/ignition.size)
                sampledPower = power
            }
            ignition
        }
        return wave[(u*wave.size).toInt().coerceIn(0, wave.lastIndex)]
    }

    private fun sample(mode: Event, t: Float, u: Float): Float {
        fun crest(position: Float, width: Float): Float {
            val distance = abs((position % 1f) - u)
            return (1f - min(distance, 1f-distance)/width).coerceIn(0f,1f)
        }
        return when (mode) {
            Event.Board -> {
                val p = t
                val folded = abs(u*2-1)
                val gain = when (kind) {
                    Seed, Nacelle -> ((p*1.65f-folded)*3).coerceIn(0f,1f)
                    Visor, Crystal -> (p*3f-u).ramp(0f,.14f)
                    Binnacle, Salvage, Tool, Carrier -> (p*1.8f).coerceAtMost(1f) *
                        if (tired) 1f - .68f * (p.ease(.31f,.36f)-p.ease(.36f,.47f)) else 1f
                    Porcelain -> crest(p,.23f)
                    Armour, Jaws -> if (folded < p*1.6f) .86f else 0f
                    Filigree -> (p*1.7f - abs(.5f-folded)*2).ramp(0f,.19f)
                    Orbit, Cargo -> if (floor(u*12) <= floor(p*17)) .88f else 0f
                }
                gain * ((1-p)*4).coerceAtMost(1f)
            }
            Event.Spool -> {
                (.1f + charge*.57f + crest(t*.48f,.16f)*.29f) * (.86f+.14f*sin(t*8))
            }
            Event.Transit -> {
                val position = warp.flow*.34f + progress*.72f
                val surge = warp.burst
                val runner = when (kind) {
                    Porcelain -> crest(position*.62f,.39f)
                    Nacelle -> crest(position,.32f) + crest(position+.5f,.17f)*.52f
                    Seed -> crest(position,.21f) + crest(position+.14f,.09f)*.6f
                    Filigree -> crest(position,.15f) + crest(position+.33f,.12f) + crest(position+.67f,.12f)
                    Visor -> crest(position*1.8f,.12f) + crest(position*1.8f+.13f,.05f)*.58f
                    Crystal -> crest(position,.10f) + crest(position+.5f,.18f)
                    Armour, Jaws -> crest(position,if (kind == Armour) .23f else .14f).ramp(.23f,.72f)
                    Carrier, Cargo -> crest(position,.24f) * if ((u*48).toInt()%3 == 0) .46f else 1f
                    Tool, Salvage -> crest(position,.26f) * if ((u*31).toInt()%5 == 0) .24f else 1f
                    Binnacle -> crest(position,.18f) + crest(1f-position%1f,.08f)*.72f
                    Orbit -> crest(position,.19f) + crest(position+.5f,.19f)
                }
                (.17f+runner*.79f+surge*(.41f+.23f*sin(t*12+u*15))).coerceAtMost(1f) * warp.power
            }
            Event.Arrive -> (1f-t.ease(.54f,.92f)) * (.21f+.79f*crest(t/.78f,.16f)) * warp.power
            Event.Boost -> sin(t*PI.toFloat()/.7f).coerceAtLeast(0f)*.5f
            Event.Impact -> {
                val side = when (face) { 0 -> 0f; 1 -> .5f; 2 -> .75f; 3 -> .25f; else -> u }
                crest(side,.16f)*(1-t/.37f).coerceAtLeast(0f)
            }
            Event.Failing -> if ((u*37).toInt()%5 < 2) 0f else .32f+.21f*sin(t*6+u*19)
            Event.Quiet, Event.Afterglow -> 0f
        }
    }

    fun hitSide() = face
    fun offset(): Float = if (event == Event.Impact) (1f-time/.37f).coerceAtLeast(0f) else 0f
    fun active() = assembly.value != null || event != Event.Quiet && event != Event.Afterglow
    fun damaged() = assembly.value == null && event == Event.Failing
    fun lightsPanels() = assembly.value != null ||
        event != Event.Quiet && event != Event.Afterglow && event != Event.Impact && event != Event.Failing

    fun keyPower(position: Float): Float {
        val clock = assembly.value ?: return intensity(position)
        val ignition = clock.key(position)
        return ignition * (1f - clock.power.ease(.91f,1f))
    }
}

internal val LocalElectronics = staticCompositionLocalOf<Electronics?> { null }

@Composable
internal fun electronics(style: DeckStyle, frame: State<DeckState>, enabled: Boolean, clock: DeckMotion?): Electronics? {
    if (!enabled) return null
    val assembly = rememberUpdatedState(clock)
    val lights = remember(style, frame) { Electronics(style, frame, assembly) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lights, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { lights.run() }
    }
    return lights
}

@Composable
internal fun Relay(modifier: Modifier) {
    val lights = LocalElectronics.current ?: return
    val c = LocalDeckStyle.current.colors
    Spacer(modifier.graphicsLayer().drawWithCache {
        val glow = Brush.radialGradient(listOf(c.accent.copy(.58f),c.accent.copy(0f)),Offset(size.width/2,size.height/2),size.width/2)
        onDrawBehind {
            val power = lights.relay
            if (power > 0f) {
                drawRect(glow,alpha = power)
                drawLine(c.accent,Offset(size.width*.31f,center.y),Offset(size.width*.69f,center.y),
                    size.height*.27f,StrokeCap.Round,alpha = power)
            }
        }
    })
}

/** The illuminated legend strip stays below both lines of type and never takes input. */
@Composable
internal fun KeyLight(modifier: Modifier, position: Float, on: Boolean) {
    val lights = LocalElectronics.current ?: return
    val c = LocalDeckStyle.current.colors
    val ink = if (on) c.onAccent else c.accent
    Spacer(modifier.graphicsLayer().drawWithCache {
        val pool = Brush.horizontalGradient(listOf(ink.copy(0f),ink,ink.copy(0f)))
        onDrawBehind {
            if (!lights.lightsPanels()) return@onDrawBehind
            val power = lights.keyPower(position)
            drawRect(pool,alpha = power*.38f)
            drawLine(pool,Offset(0f,center.y),Offset(size.width,center.y),size.height*.32f,alpha = power)
        }
    })
}

/** A travelling reflection in the rim channel. All of the text is outside this layer. */
@Composable
internal fun FrameLight(modifier: Modifier, phase: Float = 0f) {
    val lights = LocalElectronics.current ?: return
    val style = LocalDeckStyle.current
    Spacer(modifier.graphicsLayer().drawWithCache {
        val d = 1.dp.toPx()
        val w = size.width
        val h = size.height
        val inset = max(12*d,style.corner.toPx())
        val c = style.colors
        val glow = Brush.verticalGradient(0f to c.accent.copy(.34f),1f to c.accent.copy(0f),endY = 13*d)
        val horizontal = (w-2*inset).coerceAtLeast(0f)
        val count = (horizontal/(14*d)).toInt().coerceIn(1,48)
        val step = horizontal/count
        val vertical = (h-2*inset).coerceAtLeast(0f)
        val sideCount = (vertical/(14*d)).toInt().coerceIn(1,28)
        val fraction = .5f*horizontal/(horizontal+vertical).coerceAtLeast(1f)
        val gap = when (style.hero) {
            Jaws, Cargo, Carrier, Armour -> .24f
            Filigree, Seed -> .42f
            else -> 0f
        }
        onDrawBehind {
            if (step < 8*d) return@onDrawBehind
            if (lights.damaged()) {
                // Dead segments remain static on the peripheral modules.
                for (i in 1 until count step 4) {
                    val x = inset+i*step
                    drawLine(c.ground,Offset(x,3*d),Offset(x+step*.91f,3*d),5*d)
                }
            }
            if (!lights.lightsPanels()) return@onDrawBehind
            val slip = lights.warp.slip
            if (slip != 0f && vertical > 32*d) {
                // Split the rail into its two phosphors, staying within the frame padding.
                val y = inset + vertical*lights.warp.lane
                val dx = abs(slip)*4*d
                val alpha = abs(slip).coerceAtMost(1f)
                val x = if (slip > 0f) 4*d else w-4*d
                drawLine(c.ground,Offset(x,y-8*d),Offset(x,y+8*d),8*d,alpha = alpha)
                drawLine(c.secondary,Offset(x-dx,y-7*d),Offset(x-dx,y+8*d),2*d,alpha = alpha)
                drawLine(c.ink,Offset(x+dx,y-6*d),Offset(x+dx,y+10*d),2*d,alpha = alpha)
            }
            for (side in 0..1) rotate(side*180f) {
                val base = phase+side*.5f
                val power = lights.intensity(base%1f)
                drawRect(glow,Offset(inset,0f),Size(horizontal,min(h,13*d)),power)
                for (i in 0 until count) {
                    val x = inset+i*step
                    val level = lights.intensity((base+i*fraction/count)%1f)
                    if (level > .01f) drawLine(c.accent,Offset(x,3*d),Offset(x+step*(1-gap),3*d),
                        2.5f*d,alpha = level)
                }
                if (vertical > 32*d) for (i in 0 until sideCount) {
                    val level = lights.intensity((base+fraction+i*(.5f-fraction)/sideCount)%1f)
                    val y = inset + vertical*i/sideCount
                    val x = w-3.5f*d
                    if (level > .01f) drawLine(c.accent,Offset(x,y),Offset(x,y+vertical*(1-gap)/sideCount),
                        2*d,alpha = level)
                }
            }
        }
    })
}

@Composable
internal fun DialLight(modifier: Modifier) {
    val lights = LocalElectronics.current ?: return
    val s = LocalDeckStyle.current
    Spacer(modifier.graphicsLayer().drawWithCache {
        val b = Bezel(size,s.hero)
        val c = s.colors
        val count = 96
        val points = Array(count+1) { b.point(it*360f/count-90,1.081f) }
        val knots = s.hero == Seed || s.hero == Filigree
        val stepped = s.hero == Jaws || s.hero == Cargo || s.hero == Carrier
        val core = b.unit*.016f
        val reflection = Brush.radialGradient(listOf(c.accent.copy(.14f), Color.Transparent),
            b.centre, b.unit*.89f)
        onDrawBehind {
            if (!lights.active()) return@onDrawBehind
            val kick = lights.offset()
            val damaged = lights.damaged()
            if (lights.lightsPanels()) drawCircle(reflection,b.unit*.89f,alpha = lights.intensity(.5f)*.75f)
            for (i in 0 until count) {
                val glow = lights.intensity(i.toFloat()/count)
                val a = points[i]
                val z = points[i+1]
                if (damaged && glow == 0f) drawLine(c.ground,a,z,core*3.3f,alpha = .9f)
                if (glow <= .01f) continue
                val p = if (kick > 0f) a+Offset((if (i%3==0) -1 else 1)*kick*core*3,0f) else a
                val q = if (stepped) p+(z-p)*.72f else z
                drawLine(c.accent,p,q,core*5,alpha = glow*.26f)
                drawLine(if (kick > 0f) c.ink else c.accent,p,q,core*1.4f,alpha = glow)
                if (knots && i%3==0) drawCircle(c.secondary,core*1.52f,p,alpha = glow)
                if (kick > 0f) drawLine(c.ground,a,z,core*1.8f,alpha = glow)
            }
        }
    })
}

/** Interrupt only the outer four dp of the frame adjoining the struck edge.
 * This remains visible away from Flight, underneath the alarm rail. */
@Composable
internal fun ImpactTear(modifier: Modifier) {
    val lights = LocalElectronics.current ?: return
    val c = LocalDeckStyle.current.colors
    Spacer(modifier.graphicsLayer().drawWithCache {
        val d = 1.dp.toPx()
        onDrawBehind {
            val amount = lights.offset()
            if (amount <= 0f) return@onDrawBehind
            val face = lights.hitSide()
            for (i in 0..3) {
                if (face != null && face in 0..3 && face != i) continue
                val horizontal = i < 2
                val length = if (horizontal) size.width else size.height
                val edge = when (i) {
                    0 -> 8*d
                    1 -> size.height-12*d
                    2 -> 15*d
                    else -> size.width-15*d
                }
                for (j in 0..2) {
                    val lane = edge + (if (i==0 || i==2) 1 else -1)*(j+1)*d
                    val a = length*(.18f+j*.13f) + (j-1)*48*d*amount
                    val b = a + length*.32f
                    drawLine(if (j==1) c.ink else c.ground,
                        if (horizontal) Offset(a,lane) else Offset(lane,a),
                        if (horizontal) Offset(b,lane) else Offset(lane,b),1.6f*d,alpha = amount)
                }
            }
        }
    })
}
