package app.controldeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.controldeck.DeckViewModel
import app.controldeck.model.*
import app.controldeck.style.*
import app.controldeck.text.LocalStrings

private val gap = Arrangement.spacedBy(10.dp)

@Composable
internal fun FlightScreen(frame: State<DeckState>, model: DeckViewModel, ship: Flight, threats: List<Threat>) {
    val pins by model.pins.collectAsStateWithLifecycle()
    val aboard by ship.flags.select { it != null }
    if (!aboard) {
        NoShip(frame, model)
        return
    }
    val family = LocalDeckStyle.current.hero.bridge
    val clock = LocalAssembly.current
    val reported by ship.flags.select { it?.reported == true }
    val lamps by ship.flags.select { it?.lamps.orEmpty() }
    val journey by ship.flags.select {
        it?.phase == QuantumPhase.Aligning || it?.phase == QuantumPhase.Traveling
    }
    // Keep the same cached bezel under the release wave, even when the route card closes.
    val wide = journey || LocalElectronics.current?.warp?.active == true
    val rackWidth = when {
        wide -> 206.dp
        family == Bridge.Atrium -> 208.dp
        family == Bridge.Combat || family == Bridge.Driver -> 222.dp
        else -> 246.dp
    }
    val serviceWidth = when {
        wide -> 420.dp
        family == Bridge.Workshop || family == Bridge.Freight -> 294.dp
        family == Bridge.Atrium -> 250.dp
        else -> 276.dp
    }
    Column(Modifier.fillMaxSize(), gap) {
        Row(Modifier.weight(1f), gap) {
            if (lamps.isNotEmpty()) Lights(lamps, Modifier.width(rackWidth).fillMaxHeight().arrive(clock, 0))
            Hero(ship, Modifier.weight(1f).fillMaxHeight(), threats)
            if (reported) Services(ship, journey, Modifier.width(serviceWidth).fillMaxHeight())
            else Panel(Modifier.width(serviceWidth).align(Alignment.CenterVertically).arrive(clock, 1), LocalStrings.current.flightData, 16.dp) {
                DeckText(LocalStrings.current.notReported, size = 18.sp, color = LocalDeckStyle.current.colors.inkDim, lines = 6)
            }
        }
        if (pins.isNotEmpty()) KeyBank(model, ship, pins)
    }
}

@Composable
private fun Services(ship: Flight, journey: Boolean, modifier: Modifier) {
    val clock = LocalAssembly.current
    val hasDrive by ship.flags.select { it?.phase != null }
    val family = LocalDeckStyle.current.hero.bridge
    val titled = !journey && family in listOf(Bridge.Freight, Bridge.Workshop, Bridge.Driver)
    Column(modifier, gap) {
        Reserves(ship, Modifier.weight(1f).fillMaxWidth().arrive(clock, 1), compact = !titled)
        if (hasDrive) {
            QuantumPanel(ship, Modifier.height(if (journey) 202.dp else 92.dp).fillMaxWidth().arrive(clock, 2))
        }
        Metrics(ship, Modifier.weight(.96f).fillMaxWidth().arrive(clock, 3), tall = titled)
    }
}

@Composable
private fun KeyBank(model: DeckViewModel, ship: Flight, actions: List<DeckAction>) {
    val clock = LocalAssembly.current
    val str = LocalStrings.current
    val width = minOf(actions.size * 264, 1108).dp
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().height(88.dp), Alignment.Center) {
        // Fit the complete keyboard once, allowing space for the largest press receipt.
        val cell = (minOf(maxWidth, width) - 7.dp*(actions.size-1))/actions.size
        val legend = remember(actions, str, cell, measurer, density) {
            with(density) {
                val available = (cell - 39.dp).roundToPx().coerceAtLeast(1)
                (18 downTo 14).firstOrNull { points ->
                    actions.all { action ->
                        val label = ActionNames.label(action.id, str)
                        val lines = if (label.length < 22 || ActionNames.needsConfirmation(action.id)) 2 else 3
                        !measurer.measure(label, legendStyle(points.sp), maxLines = lines,
                            constraints = Constraints(maxWidth = available)).hasVisualOverflow
                    }
                }?.sp ?: 14.sp
            }
        }
        Row(Modifier.width(width).fillMaxHeight(), Arrangement.spacedBy(7.dp)) {
            actions.forEachIndexed { index, action ->
                key(action.id) {
                    val on by ship.flags.select { it != null && isOn(action.id, it) }
                    val position = clock?.keyPosition(index, actions.size) ?: (index+.5f)/actions.size
                    Box(Modifier.weight(1f).fillMaxHeight().ignite(clock, position)) {
                        ActionPad(action, model, Modifier.fillMaxSize(), on = on, legend = legend)
                        KeyLight(Modifier.align(Alignment.BottomCenter).fillMaxWidth(.62f).height(7.dp),
                            position, on)
                    }
                }
            }
        }
    }
}

private fun legendStyle(size: TextUnit) = TextStyle(fontSize = size, fontWeight = FontWeight.Bold,
    fontFamily = DeckFonts.SofiaSemiCondensed, lineHeight = size * 1.14f, textAlign = TextAlign.Center)

private fun isOn(id: String, ship: Flight.Flags) = when (id) {
    "v_toggle_landing_system", "v_deploy_landing_system" -> ship.gear == Deploy.Deployed
    "v_lights" -> ship.lights
    "v_toggle_qdrive_engagement" -> ship.phase == QuantumPhase.Traveling
    "v_master_mode_set_scm" -> ship.mode == MasterMode.Scm
    "v_master_mode_set_stealth" -> ship.mode == MasterMode.Stealth
    else -> false
}

@Composable
fun ActionPad(
    action: DeckAction, model: DeckViewModel, modifier: Modifier,
    on: Boolean = false, system: SystemId? = null, legend: TextUnit = 17.sp,
) {
    val s = LocalDeckStyle.current
    val str = LocalStrings.current
    val guarded = ActionNames.needsConfirmation(action.id)
    val note by model.note.collectAsStateWithLifecycle()
    val mine = note?.takeIf { it.actionId == action.id }
    KeySurface(modifier,on,guarded,input = { source ->
        Modifier.combinedClickable(
            interactionSource = source, indication = null, role = Role.Button,
            onClick = { if (guarded) model.warnHold(action) else model.press(action, long = false) },
            onLongClick = { model.press(action, long = true) },
        )
    }) { ink ->
        @Composable
        fun Indicator() {
            if (mine != null) DeckText(if (mine.result.ok) "✓" else "!", size = 15.sp, color = ink, weight = FontWeight.Bold)
            else if (on) Spacer(Modifier.size(8.dp).background(ink, CircleShape))
        }
        if (system != null) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                Indicator()
                BasicText(str.system(system), Modifier.weight(1f), maxLines = if (guarded) 1 else 2,
                    style = TextStyle(color = ink, fontSize = 16.sp, lineHeight = 17.sp,
                        fontFamily = DeckFonts.SofiaSemiCondensed, fontWeight = FontWeight.Medium))
                DeckText(if (on) str.on else str.off, size = 14.sp, color = ink, font = DeckFonts.Play)
            }
        } else {
            val label = ActionNames.label(action.id, str)
            if (!guarded && label.length < 22) CommandGlyph(action.id, if (ink == s.colors.onAccent) ink else s.colors.accent)
            Row(Modifier.weight(1f, fill = false), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                Indicator()
                BasicText(label, maxLines = 3, style = legendStyle(legend).copy(color = ink))
            }
        }
        if (guarded) DeckText("▲  ${str.holdToConfirm}", size = 13.sp,
            color = if (ink == s.colors.onAccent) ink else s.colors.warning, weight = FontWeight.Bold)
    }
}

private data class Indicators(
    val mode: MasterMode?, val modeReady: Boolean, val gear: Deploy?, val vtol: Deploy?,
    val landed: Boolean, val doorsOpen: Boolean?, val doorsLocked: Boolean?, val lights: Boolean,
)

@Composable
fun ShipFacts(frame: State<DeckState>, modifier: Modifier) {
    val ship = frame.select { state ->
        state.ship?.let { Indicators(it.mode, it.modeReady, it.gear, it.vtol, it.landed, it.doorsOpen, it.doorsLocked, it.lights) }
    }.value ?: return
    val str = LocalStrings.current
    val c = LocalDeckStyle.current.colors
    val data = buildList {
        ship.mode?.takeIf { it != MasterMode.Unknown }?.let {
            add(str.mode(it) + if (ship.modeReady) "" else " · ${str.changingMode}")
        }
        ship.gear?.let { add("${str.gear} ${str.deploy(it)}") }
        ship.vtol?.let { add("${str.vtol} ${str.deploy(it)}") }
        if (ship.landed) add(str.onSurface)
        when {
            ship.doorsOpen == true -> add(str.doorsOpen)
            ship.doorsLocked == true -> add(str.doorsLocked)
            ship.doorsOpen == false -> add(str.doorsClosed)
            ship.doorsLocked == false -> add(str.doorsUnlocked)
        }
        add(if (ship.lights) str.lightsOn else str.lightsOff)
    }
    Row(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        data.forEachIndexed { i, item ->
            val mode = i == 0 && ship.mode != null && ship.mode != MasterMode.Unknown
            val color = when {
                mode && !ship.modeReady || item == str.doorsOpen -> c.caution
                mode -> c.accent
                else -> c.inkDim
            }
            if (i != 0) Spacer(Modifier.width(1.dp).height(16.dp).background(c.edge))
            FitText(item, Modifier.weight(item.length.coerceIn(8,17).toFloat(),fill = false), 16.sp, color,
                font = DeckFonts.SofiaSemiCondensed, lines = 2, align = TextAlign.Center)
        }
    }
}

@Composable
private fun NoShip(frame: State<DeckState>, model: DeckViewModel) {
    val link by frame.select { it.link }
    val hasPilot by frame.select { it.pilot != null }
    val str = LocalStrings.current
    val s = LocalDeckStyle.current
    Row(Modifier.fillMaxSize(), Arrangement.spacedBy(32.dp), Alignment.CenterVertically) {
        val clock = LocalAssembly.current
        Instrument(s, Modifier.weight(1f).fillMaxHeight(.8f).lockBezel(clock))
        Column(Modifier.weight(1.25f).arrive(clock, 1), Arrangement.spacedBy(18.dp)) {
            FitText(str.noShipTitle(link,hasPilot), max = 32.sp, lines = 2)
            DeckText(str.noShipHelp(link,hasPilot),size = 19.sp,color = s.colors.inkDim,lines = 5)
            if (link != LinkPhase.Live) DeckButton(str.showDemo,{ model.setDemo(true) },Modifier.size(230.dp,64.dp))
        }
    }
}
