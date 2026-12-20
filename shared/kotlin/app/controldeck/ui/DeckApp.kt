package app.controldeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.controldeck.DeckViewModel
import app.controldeck.model.*
import app.controldeck.style.*
import app.controldeck.text.LocalStrings
import app.controldeck.text.Strings

enum class Screen(val label: (Strings) -> String) {
    Flight({ it.navFlight }), Systems({ it.navSystems }), Pilot({ it.navPilot }),
    Actions({ it.navActions }), Style({ it.navStyle }), Link({ it.navLink }),
}

private fun styleFor(id: String) = DeckStyles.all.firstOrNull { it.id == id } ?: DeckStyles.Rsi

@Composable
fun DeckApp(model: DeckViewModel) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val frame = model.state.collectAsStateWithLifecycle()
    var saved by rememberSaveable { mutableStateOf(Screen.Flight) }
    val nav = remember(model) { DeckNavigation(saved, styleFor(settings.styleId)) }
    SideEffect {
        saved = nav.current.screen
        nav.effects = settings.effects
    }
    LaunchedEffect(model) {
        model.seat.collect { change ->
            nav.seat(change, styleFor(model.settings.value.styleId))
        }
    }
    LaunchedEffect(settings.styleId) { nav.style(styleFor(model.settings.value.styleId)) }
    val threats by frame.select { state ->
        // The tracker indexes a single bubble as face zero. It has no front bearing.
        if (state.threats.isNotEmpty() && state.ship?.shieldFaces?.size == 1)
            state.threats.map { if (it.face == null) it else it.copy(face = null) }
        else state.threats
    }

    val current = nav.current
    val requested = nav.motion
    val motion = requested?.takeIf { threats.isEmpty() && (settings.effects || it.passage == Passage.Fade) }
    LaunchedEffect(requested, motion) {
        if (motion != null) {
            current.surfaces.awaitReady()
            motion.play()
        }
        nav.finish(requested)
    }

    // Retain the original keyed composition, including its cached prints, until covered.
    val exposed by remember(motion) {
        derivedStateOf(structuralEqualityPolicy()) { motion != null && motion.cover < 1f }
    }
    val scenes = if (motion != null && exposed) listOf(motion.from, current) else listOf(current)
    CompositionLocalProvider(LocalStrings provides settings.language.strings) {
        Formed {
            for (scene in scenes) key(scene) {
                val incoming = current === scene
                val assembly = motion?.takeIf {
                    if (incoming) it.passage == Passage.Board else it.passage == Passage.Leave
                }
                val lights = electronics(scene.style, frame, settings.effects, scene.screen == Screen.Flight && incoming, assembly)
                CompositionLocalProvider(LocalDeckStyle provides scene.style, LocalElectronics provides lights,
                    LocalSurfaceBatch provides scene.surfaces, LocalAssembly provides assembly) {
                    val modifier = Modifier.fillMaxSize().onGloballyPositioned { scene.surfaces.placed.complete(Unit) }
                    DeckScene(scene, model, frame, nav, if (incoming) threats else emptyList(),
                        if (incoming && motion != null) modifier.entrance(motion, scene.style) else modifier)
                }
            }
        }
    }
}

@Composable
private fun DeckScene(
    scene: Scene, model: DeckViewModel, frame: State<DeckState>, nav: DeckNavigation,
    threats: List<Threat>, modifier: Modifier,
) {
    val screen = scene.screen
    val style = scene.style
    Box(modifier) {
        Spacer(Modifier.matchParentSize().graphicsLayer().deckBackdrop(style))
        DeckFrame(frame, model, screen, nav::tab) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (screen) {
                    Screen.Flight -> {
                        val strings = LocalStrings.current
                        val flight = remember(strings) { Flight(strings, model.state.value.ship) }
                        val lights = rememberUpdatedState(LocalElectronics.current)
                        if (scene === nav.current) LaunchedEffect(flight) {
                            snapshotFlow { frame.value }.collect { state ->
                                // Keep the last real sample through SeatWatch's one-second grace
                                // period. Left retires this scene, including the retained sample.
                                if (state.ship != null || state.link != LinkPhase.Live || state.pilot == null)
                                    flight.update(state.ship)
                                lights.value?.follow(state)
                            }
                        }
                        FlightScreen(frame, model, flight, threats)
                    }
                    Screen.Systems -> SystemsScreen(frame, model)
                    Screen.Pilot -> PilotScreen(frame)
                    Screen.Actions -> ActionsScreen(model)
                    Screen.Style -> StyleScreen(model) { choice ->
                        nav.style(choice, picked = true)
                        model.chooseStyle(choice.id)
                    }
                    Screen.Link -> LinkScreen(frame, model)
                }
            }
        }
        if (threats.firstOrNull()?.kind == ThreatKind.Hit) ImpactTear(Modifier.matchParentSize())
        AlarmRims(threats)
        if (screen != Screen.Flight) ThreatOverlay(threats, Modifier.align(Alignment.Center))
    }
}

/** The tabs share the header on a wide deck. Held upright they go to the bottom, next to the thumbs. */
@Composable
private fun DeckFrame(
    frame: State<DeckState>, model: DeckViewModel, screen: Screen, select: (Screen) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val form = LocalForm.current
    val room = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)
    when (form) {
        Form.Wide -> Column(room.padding(start = 15.dp, end = 15.dp, top = 8.dp, bottom = 12.dp)) {
            Header(frame, screen, select, 62.dp)
            ContextLine(frame, model, screen, Modifier.fillMaxWidth().height(42.dp))
            Spacer(Modifier.height(10.dp))
            content()
        }
        Form.Tall -> Column(room.padding(start = 15.dp, end = 15.dp, top = 8.dp, bottom = 12.dp)) {
            Header(frame, screen, select, 62.dp)
            ContextLine(frame, model, screen, Modifier.fillMaxWidth().height(42.dp))
            Spacer(Modifier.height(10.dp))
            content()
            Spacer(Modifier.height(10.dp))
            TabBar(screen, select, Modifier.fillMaxWidth().height(68.dp))
        }
        Form.Phone -> Column(room.padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp)) {
            Header(frame, screen, select, 48.dp)
            ContextLine(frame, model, screen, Modifier.fillMaxWidth().height(34.dp))
            Spacer(Modifier.height(7.dp))
            content()
            Spacer(Modifier.height(7.dp))
            TabBar(screen, select, Modifier.fillMaxWidth().height(56.dp))
        }
        Form.Strip -> Row(room.padding(8.dp), Arrangement.spacedBy(7.dp)) {
            TabRail(screen, select, Modifier.width(54.dp).fillMaxHeight())
            Column(Modifier.weight(1f)) {
                val link by frame.select { it.link }
                Row(Modifier.fillMaxWidth().height(34.dp), Arrangement.spacedBy(7.dp)) {
                    ContextLine(frame, model, screen, Modifier.weight(1f).fillMaxHeight())
                    Box(Modifier.width(136.dp).fillMaxHeight().clickable { select(Screen.Link) }) { LinkBadge(link) }
                }
                Spacer(Modifier.height(7.dp))
                content()
            }
        }
    }
}

@Composable
private fun Header(frame: State<DeckState>, screen: Screen, select: (Screen) -> Unit, height: Dp) {
    val link by frame.select { it.link }
    val form = LocalForm.current
    val s = LocalDeckStyle.current
    val str = LocalStrings.current
    val name by frame.select { it.ship?.name ?: it.pilot?.name?.takeIf(String::isNotBlank) ?: str.deckName }
    Box(Modifier.fillMaxWidth().height(height).surface(s, Surface.Header)) {
        FrameLight(Modifier.matchParentSize())
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            FitText(name, Modifier.weight(1f).padding(horizontal = 10.dp, vertical = if (form.pocket) 3.dp else 6.dp),
                max = if (form.pocket) 20.sp else 25.sp, lines = 2,
                weight = FontWeight.Bold, font = if (name.length > 30) DeckFonts.SofiaSemiCondensed else s.body)
            if (form == Form.Wide) Screen.entries.forEach { item ->
                Tab(item, item == screen, Modifier.width(87.dp).fillMaxHeight()) { select(item) }
            }
            Box(Modifier.width(if (form.pocket) 142.dp else 181.dp).fillMaxHeight().padding(start = 12.dp, end = if (form.pocket) 5.dp else 0.dp)
                .clickable { select(Screen.Link) }, Alignment.Center) { LinkBadge(link) }
        }
    }
}

@Composable
private fun TabBar(screen: Screen, select: (Screen) -> Unit, modifier: Modifier) {
    Box(modifier.surface(LocalDeckStyle.current, Surface.Header)) {
        FrameLight(Modifier.matchParentSize())
        Row(Modifier.fillMaxSize().padding(horizontal = 4.dp)) {
            Screen.entries.forEach { item ->
                Tab(item, item == screen, Modifier.weight(1f).fillMaxHeight()) { select(item) }
            }
        }
    }
}

@Composable
private fun TabRail(screen: Screen, select: (Screen) -> Unit, modifier: Modifier) {
    Box(modifier.surface(LocalDeckStyle.current, Surface.Panel)) {
        Column(Modifier.fillMaxSize().padding(vertical = 4.dp)) {
            Screen.entries.forEach { item ->
                Tab(item, item == screen, Modifier.weight(1f).fillMaxWidth(), named = false) { select(item) }
            }
        }
    }
}

@Composable
private fun Tab(item: Screen, active: Boolean, modifier: Modifier, named: Boolean = true, onClick: () -> Unit) {
    val s = LocalDeckStyle.current
    val label = item.label(LocalStrings.current)
    val ink = if (active) s.colors.accent else s.colors.inkDim
    Column(modifier.background(if (active) ink.copy(.09f) else Color.Transparent)
        .drawBehind {
            val line = 2.dp.toPx()
            if (active) drawRect(ink, if (named) Offset(0f, size.height - line) else Offset.Zero,
                if (named) Size(size.width, line) else Size(line, size.height))
        }.clickable(role = Role.Tab, onClickLabel = label, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        NavGlyph(item, ink)
        if (named) {
            Spacer(Modifier.height(3.dp))
            FitText(label, max = 15.sp, color = ink, font = DeckFonts.Play)
        }
    }
}

@Composable
private fun NavGlyph(item: Screen, ink: Color) {
    Spacer(Modifier.size(22.dp).drawBehind {
        val d = size.width / 22f
        val pen = Stroke(d * 1.6f)
        fun line(x: Int, y: Int, u: Int, v: Int) =
            drawLine(ink, Offset(x*d, y*d), Offset(u*d, v*d), pen.width)
        when (item) {
            Screen.Flight -> {
                drawArc(ink, 145f, 250f, false, Offset(d, d), Size(20*d,20*d), style = pen)
                line(5,16,11,9)
                line(11,9,17,16)
                line(11,2,11,5)
            }
            Screen.Systems -> repeat(3) {
                val y = 4 + it * 7
                val x = if (it == 1) 15 else 7
                line(1,y,x-3,y)
                line(x+3,y,21,y)
                drawCircle(ink, 2.5f*d, Offset(x*d,y*d), style = pen)
            }
            Screen.Pilot -> {
                drawCircle(ink, 4*d, Offset(11*d,6*d), style = pen)
                drawArc(ink, 180f, 180f, false, Offset(3*d,13*d), Size(16*d,14*d), style = pen)
            }
            Screen.Actions -> repeat(4) {
                drawRect(ink, Offset((3 + 10*(it%2))*d, (3 + 10*(it/2))*d), Size(6*d,6*d), style = pen)
            }
            Screen.Style -> {
                line(1,7,11,2)
                line(11,2,21,7)
                for (y in 7..15 step 4) {
                    line(1,y,11,y+5)
                    line(11,y+5,21,y)
                }
            }
            Screen.Link -> {
                drawCircle(ink, 2*d)
                for (r in listOf(6*d,10*d)) for (a in listOf(-45f,135f)) {
                    drawArc(ink, a, 90f, false, center - Offset(r,r), Size(2*r,2*r), style = pen)
                }
            }
        }
    })
}

@Composable
fun LinkBadge(phase: LinkPhase) {
    val c = LocalDeckStyle.current.colors
    val (mark, color) = when (phase) {
        LinkPhase.Live -> "●" to c.ok
        LinkPhase.Demo -> "◇" to c.secondary
        LinkPhase.Connecting -> "…" to c.inkDim
        LinkPhase.Stale, LinkPhase.NeedsPassphrase -> "▲" to c.caution
        LinkPhase.WrongPassphrase, LinkPhase.GameNotReachable,
        LinkPhase.PcNotReachable, LinkPhase.KeyRefused -> "■" to c.warning
    }
    Box(Modifier.fillMaxWidth().height(if (LocalForm.current.pocket) 34.dp else 40.dp)
        .background(color.copy(.11f), LocalDeckStyle.current.silhouette(.5f)),
        Alignment.Center) {
        FitText("$mark ${LocalStrings.current.link(phase)}", max = 17.sp, color = color, weight = FontWeight.Bold, font = DeckFonts.Play)
    }
}

@Composable
private fun ContextLine(frame: State<DeckState>, model: DeckViewModel, screen: Screen, modifier: Modifier) {
    val pocket = LocalForm.current.pocket
    val note by model.note.collectAsStateWithLifecycle()
    val s = LocalDeckStyle.current
    val c = s.colors
    val str = LocalStrings.current
    val place by frame.select { state ->
        state.pilot?.let { Place(it.location, it.jurisdiction, it.armistice, it.crimeStat) }
    }
    val p = place
    val aboard by frame.select { it.ship?.reported == true }
    Row(modifier.background(c.panel).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // A phone has room for one thing at a time: the answer to a press, the ship, or the place.
        val facts = aboard && screen == Screen.Flight
        if (facts && !(pocket && note != null)) {
            ShipFacts(frame, Modifier.weight(1.95f))
        } else if (!pocket) {
            FitText(s.title, Modifier.weight(1f), 19.sp, c.accent, font = s.display)
        }
        val result = note
        if (result != null) {
            val color = if (result.result.ok) c.ok else c.warning
            FitText((if (result.result.ok) "✓ " else "! ") + str.press(result.result), Modifier.weight(1f),
                17.sp, color, align = TextAlign.End)
        } else if (p != null && !(pocket && facts)) {
            val where = p.location.takeLast(2).reversed().joinToString("  /  ")
            val law = listOfNotNull(p.jurisdiction, str.armistice.takeIf { p.armistice }).joinToString("  ·  ")
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                if (where.isNotEmpty()) FitText(where, max = 16.sp)
                if (law.isNotEmpty() && !pocket) DeckText(law, size = 13.sp, color = c.inkDim)
            }
        }
        if (p != null && p.crimeStat > 0) DeckText("! ${str.crime} ${p.crimeStat}", size = 14.sp, color = c.warning)
    }
}

private data class Place(
    val location: List<String>, val jurisdiction: String?, val armistice: Boolean, val crimeStat: Int,
)
