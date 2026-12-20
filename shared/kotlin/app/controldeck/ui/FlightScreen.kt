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
import androidx.compose.ui.unit.Dp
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
    when (LocalForm.current) {
        Form.Wide -> Column(Modifier.fillMaxSize(), gap) {
            Row(Modifier.weight(1f), gap) {
                if (lamps.isNotEmpty()) Lights(lamps, Modifier.width(rackWidth).fillMaxHeight().arrive(clock, 0))
                Hero(ship, Modifier.weight(1f).fillMaxHeight(), threats)
                if (reported) Services(ship, journey, Modifier.width(serviceWidth).fillMaxHeight())
                else NotReported(Modifier.width(serviceWidth).align(Alignment.CenterVertically).arrive(clock, 1))
            }
            if (pins.isNotEmpty()) KeyBank(model, ship, pins, Modifier.fillMaxWidth(), pins.size, 88.dp)
        }
        Form.Tall -> BoxWithConstraints(Modifier.fillMaxSize()) {
            // An iPad is shorter than an Android tablet. What it lacks must not come out of the main instrument.
            val short = maxHeight < 960.dp
            Column(Modifier.fillMaxSize(), gap) {
                Hero(ship, Modifier.weight(1f).fillMaxWidth(), threats)
                if (lamps.isNotEmpty()) {
                    val line = Modifier.fillMaxWidth().arrive(clock, 0)
                    if (short) LampLine(lamps, ship, false, line.height(36.dp)) else LampGrid(lamps, line)
                }
                if (!reported) NotReported(Modifier.fillMaxWidth().arrive(clock, 1))
                else if (journey) Row(Modifier.fillMaxWidth().height(196.dp), gap) {
                    QuantumPanel(ship, Modifier.weight(1.7f).fillMaxHeight().arrive(clock, 2))
                    Reserves(ship, Modifier.weight(1f).fillMaxHeight().arrive(clock, 1), compact = true)
                } else Row(Modifier.fillMaxWidth().height(if (short) 132.dp else 148.dp), gap) {
                    Reserves(ship, Modifier.weight(1f).fillMaxHeight().arrive(clock, 1), compact = true)
                    if (ship.hasDrive) QuantumPanel(ship, Modifier.weight(.72f).fillMaxHeight().arrive(clock, 2))
                    Metrics(ship, Modifier.weight(1f).fillMaxHeight().arrive(clock, 3))
                }
                if (pins.isNotEmpty()) KeyBank(model, ship, pins, Modifier.fillMaxWidth(),
                    if (pins.size > 5) (pins.size + 1) / 2 else pins.size, if (short) 72.dp else 84.dp)
            }
        }
        Form.Phone -> Column(Modifier.fillMaxSize(), Arrangement.spacedBy(7.dp)) {
            Hero(ship, Modifier.weight(1f).fillMaxWidth(), threats)
            if (lamps.isNotEmpty()) LampLine(lamps, ship, !journey, Modifier.fillMaxWidth().height(32.dp).arrive(clock, 0))
            if (!reported) NotReported(Modifier.fillMaxWidth().arrive(clock, 1))
            else if (journey) QuantumPanel(ship, Modifier.height(138.dp).fillMaxWidth().arrive(clock, 2))
            else Row(Modifier.fillMaxWidth().height(124.dp), Arrangement.spacedBy(7.dp)) {
                Reserves(ship, Modifier.weight(1f).fillMaxHeight().arrive(clock, 1), compact = true)
                Metrics(ship, Modifier.weight(1f).fillMaxHeight().arrive(clock, 3))
            }
            if (pins.isNotEmpty()) KeyBank(model, ship, pins, Modifier.fillMaxWidth(), minOf(pins.size, 4), 70.dp)
        }
        Form.Strip -> Row(Modifier.fillMaxSize(), Arrangement.spacedBy(7.dp)) {
            Hero(ship, Modifier.weight(1f).fillMaxHeight(), threats)
            Column(Modifier.width(226.dp).fillMaxHeight(), Arrangement.spacedBy(7.dp)) {
                if (lamps.isNotEmpty()) LampLine(lamps, ship, !journey, Modifier.fillMaxWidth().height(32.dp).arrive(clock, 0))
                if (!reported) NotReported(Modifier.fillMaxWidth().arrive(clock, 1))
                else if (journey) QuantumPanel(ship, Modifier.weight(1f).fillMaxWidth().arrive(clock, 2))
                else {
                    Reserves(ship, Modifier.weight(1f).fillMaxWidth().arrive(clock, 1), compact = true)
                    Metrics(ship, Modifier.weight(1f).fillMaxWidth().arrive(clock, 3))
                }
            }
            if (pins.isNotEmpty()) KeyBank(model, ship, pins, Modifier.width(212.dp).fillMaxHeight(), 2, null)
        }
    }
}

private val Flight.hasDrive: Boolean
    @Composable get() = flags.select { it?.phase != null }.value

@Composable
private fun NotReported(modifier: Modifier) = Panel(modifier, LocalStrings.current.flightData, 16.dp) {
    DeckText(LocalStrings.current.notReported, size = 18.sp, color = LocalDeckStyle.current.colors.inkDim, lines = 6)
}

@Composable
private fun Services(ship: Flight, journey: Boolean, modifier: Modifier) {
    val clock = LocalAssembly.current
    val family = LocalDeckStyle.current.hero.bridge
    val titled = !journey && family in listOf(Bridge.Freight, Bridge.Workshop, Bridge.Driver)
    Column(modifier, gap) {
        Reserves(ship, Modifier.weight(1f).fillMaxWidth().arrive(clock, 1), compact = !titled)
        if (ship.hasDrive) {
            QuantumPanel(ship, Modifier.height(if (journey) 202.dp else 92.dp).fillMaxWidth().arrive(clock, 2))
        }
        Metrics(ship, Modifier.weight(.96f).fillMaxWidth().arrive(clock, 3), tall = titled)
    }
}

/** [rowHeight] null means that the rows share the height the bank is given. */
@Composable
private fun KeyBank(
    model: DeckViewModel, ship: Flight, actions: List<DeckAction>, modifier: Modifier, columns: Int, rowHeight: Dp?,
) {
    val clock = LocalAssembly.current
    val str = LocalStrings.current
    val pocket = LocalForm.current.pocket
    val width = minOf(columns * 264, 1108).dp
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier, Alignment.Center) {
        // Fit the complete keyboard once, allowing space for the largest press receipt.
        val cell = (minOf(maxWidth, width) - 7.dp*(columns-1))/columns
        val legend = remember(actions, str, cell, measurer, density, pocket) {
            with(density) {
                val available = (cell - if (pocket) 20.dp else 39.dp).roundToPx().coerceAtLeast(1)
                val sizes = if (pocket) 15 downTo 11 else 18 downTo 14
                sizes.firstOrNull { points ->
                    actions.all { action ->
                        val label = ActionNames.label(action.id, str)
                        val lines = if (label.length < 22 || ActionNames.needsConfirmation(action.id)) 2 else 3
                        !measurer.measure(label, legendStyle(points.sp), maxLines = lines,
                            constraints = Constraints(maxWidth = available)).hasVisualOverflow
                    }
                }?.sp ?: sizes.last.sp
            }
        }
        val spacing = Arrangement.spacedBy(7.dp)
        Column(if (rowHeight == null) Modifier.fillMaxSize() else Modifier.width(width), spacing) {
            actions.chunked(columns).forEachIndexed { r, row ->
                Row(Modifier.fillMaxWidth().then(if (rowHeight == null) Modifier.weight(1f) else Modifier.height(rowHeight)), spacing) {
                    row.forEachIndexed { c, action ->
                        val index = r * columns + c
                        key(action.id) {
                            val on by ship.flags.select { it != null && isOn(action.id, it) }
                            val position = clock?.keyPosition(index, actions.size) ?: ((index+.5f)/actions.size)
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
            val pocket = LocalForm.current.pocket
            if (pocket && mine != null) Indicator()
            else if (!guarded && label.length < 22) CommandGlyph(action.id, if (ink == s.colors.onAccent) ink else s.colors.accent)
            Row(Modifier.weight(1f, fill = false), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                // A small key has no width to spare. There the answer to a press takes the symbol's place.
                if (!pocket) Indicator()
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
    val clock = LocalAssembly.current
    val form = LocalForm.current
    BesideOrBelow(
        { modifier -> Instrument(s, modifier.lockBezel(clock)) },
        Modifier.arrive(clock, 1),
    ) {
        FitText(str.noShipTitle(link,hasPilot), max = if (form.pocket) 24.sp else 32.sp, lines = 2)
        DeckText(str.noShipHelp(link,hasPilot),size = if (form.pocket) 16.sp else 19.sp,color = s.colors.inkDim,lines = 5)
        if (link != LinkPhase.Live) DeckButton(str.showDemo,{ model.setDemo(true) },Modifier.size(230.dp,if (form.pocket) 52.dp else 64.dp))
    }
}

/** A quiet instrument with a few words: next to it on a wide deck, under it on an upright one. */
@Composable
internal fun BesideOrBelow(
    instrument: @Composable (Modifier) -> Unit, modifier: Modifier = Modifier, words: @Composable ColumnScope.() -> Unit,
) {
    val form = LocalForm.current
    val spacing = Arrangement.spacedBy(if (form.pocket) 10.dp else 18.dp)
    if (form == Form.Wide || form == Form.Strip) {
        Row(Modifier.fillMaxSize(), Arrangement.spacedBy(32.dp), Alignment.CenterVertically) {
            instrument(Modifier.weight(1f).fillMaxHeight(.8f))
            Column(modifier.weight(1.25f), spacing, content = words)
        }
    } else {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), Arrangement.spacedBy(28.dp, Alignment.CenterVertically)) {
            instrument(Modifier.fillMaxWidth().weight(1f, fill = false).aspectRatio(1.15f))
            Column(modifier.fillMaxWidth(), spacing, content = words)
        }
    }
}
