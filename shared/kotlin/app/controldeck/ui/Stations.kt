package app.controldeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.controldeck.DeckViewModel
import app.controldeck.model.*
import app.controldeck.style.*
import app.controldeck.text.LocalStrings

@Composable
fun SystemsScreen(frame: State<DeckState>, model: DeckViewModel) {
    val str = LocalStrings.current
    val aboard by frame.select { it.ship != null }
    val power by frame.select { it.ship?.power }.select { list -> list.orEmpty().filter { it.available } }
    val assists by frame.select { it.ship?.assists }.select { list -> list.orEmpty().filter { it.available } }
    val weapons = frame.select { it.weapons }.value
    if (!aboard || power.isEmpty() && assists.isEmpty() && weapons == null) {
        Empty(str.systemsEmpty)
        return
    }
    when (val form = LocalForm.current) {
        Form.Wide -> Row(Modifier.fillMaxSize(),gutter) {
            if (power.isNotEmpty() || assists.isNotEmpty()) {
                Column(Modifier.weight(1.75f).fillMaxHeight(),gutter) {
                    if (power.isNotEmpty()) Switches(model, str.power,power,3,Modifier.weight(.86f).fillMaxWidth())
                    if (assists.isNotEmpty()) Switches(model, str.flightAssists,assists,2,Modifier.weight(1.14f).fillMaxWidth())
                }
            }
            if (weapons != null) Column(Modifier.weight(1f).fillMaxHeight(),gutter) {
                Guns(weapons,Modifier.weight(1f).fillMaxWidth())
                Countermeasures(weapons,Modifier.fillMaxWidth())
            }
        }
        Form.Tall -> Column(Modifier.fillMaxSize(),gutter) {
            if (power.isNotEmpty()) Switches(model, str.power,power,3,Modifier.weight(.8f).fillMaxWidth())
            if (assists.isNotEmpty()) Switches(model, str.flightAssists,assists,2,Modifier.weight(1.1f).fillMaxWidth())
            if (weapons != null) Row(Modifier.height(268.dp),gutter) {
                Guns(weapons,Modifier.weight(1.3f).fillMaxHeight())
                Countermeasures(weapons,Modifier.weight(1f).fillMaxHeight())
            }
        }
        Form.Phone, Form.Strip -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),gutter) {
            val columns = if (form == Form.Strip) 4 else 2
            // Every switch keeps a full-size touch target. The page scrolls instead.
            fun room(count: Int) = Modifier.fillMaxWidth().height((58 + (count + columns - 1) / columns * 60).dp)
            if (power.isNotEmpty()) Switches(model, str.power,power,columns,room(power.size))
            if (assists.isNotEmpty()) Switches(model, str.flightAssists,assists,columns,room(assists.size))
            if (weapons != null) {
                Guns(weapons,Modifier.fillMaxWidth().height((100 + 66 * weapons.list.size.coerceIn(1,4)).dp))
                Countermeasures(weapons,Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Switches(model: DeckViewModel, title: String, items: List<Toggle>, columns: Int, modifier: Modifier) {
    val str = LocalStrings.current
    val s = LocalDeckStyle.current
    val c = s.colors
    val offered by model.actions.collectAsStateWithLifecycle()
    Panel(modifier, padding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Section(title,Modifier.weight(1f))
            DeckText("   ${items.count { it.active }} / ${items.size}  ${str.on}",size = 16.sp,color = c.accent)
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.weight(1f),Arrangement.spacedBy(6.dp)) {
            items.chunked(columns).forEach { row ->
                Row(Modifier.weight(1f),Arrangement.spacedBy(7.dp)) {
                    row.forEach tile@{ toggle ->
                        val action = SystemActions.toggleFor(toggle.id, offered)
                        if (action != null) {
                            ActionPad(action, model, Modifier.weight(1f).fillMaxHeight(),
                                on = toggle.active, system = toggle.id)
                            return@tile
                        }
                        val active = toggle.active
                        Row(Modifier.weight(1f).fillMaxHeight()
                            .background(if (active) c.track.copy(.56f) else c.ground.copy(.68f),s.silhouette(.36f))
                            .padding(horizontal = 10.dp),Arrangement.spacedBy(9.dp),Alignment.CenterVertically) {
                            Spacer(Modifier.size(4.dp,21.dp).background(if (active) c.accent else c.edge))
                            FitText(str.system(toggle.id),Modifier.weight(1f),17.sp,if (active) c.ink else c.inkDim,
                                font = DeckFonts.SofiaSemiCondensed,lines = 2)
                            DeckText(if (active) str.on else str.off,size = 14.sp,color = if (active) c.accent else c.inkDim)
                        }
                    }
                    repeat(columns-row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun Guns(w: Weapons, modifier: Modifier) {
    val str = LocalStrings.current
    val s = LocalDeckStyle.current
    val c = s.colors
    Panel(modifier,str.weapons) {
        if (w.group.isNotBlank()) FitText("${str.weaponGroup}  /  ${w.group}",max = 19.sp,lines = 2)
        Spacer(Modifier.height(12.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),Arrangement.spacedBy(8.dp)) {
            w.list.forEach { gun ->
                val ready = gun.powered && gun.ready
                Row(Modifier.fillMaxWidth().heightIn(min = 58.dp)
                    .background(if (gun.inGroup) c.track.copy(.6f) else c.ground.copy(.58f),s.silhouette(.45f))
                    .padding(10.dp),Arrangement.spacedBy(10.dp),Alignment.CenterVertically) {
                    DeckText(if (gun.inGroup) "◆" else "◇",color = c.accent)
                    FitText(gun.name,Modifier.weight(1f),18.sp,lines = 2)
                    DeckText(when {
                        !gun.powered -> str.weaponNoPower
                        ready -> str.weaponReady
                        else -> str.weaponNotReady
                    },color = if (ready) c.ok else c.inkDim,size = 15.sp)
                }
            }
        }
    }
}

@Composable
private fun Countermeasures(w: Weapons, modifier: Modifier) {
    val str = LocalStrings.current
    Panel(modifier) {
        if (w.decoys != null || w.noise != null) Row(Modifier.height(84.dp),gutter) {
            w.decoys?.let { BigValue(str.decoys,it.toString(),Modifier.weight(1f)) }
            w.noise?.let { BigValue(str.noise,it.toString(),Modifier.weight(1f)) }
        }
        Fact(str.gimbals,if (w.gimbalsLocked) str.gimbalsLocked else str.gimbalsFree,Modifier.height(36.dp))
        Fact(str.staggeredFire,if (w.staggered) str.on else str.off,Modifier.height(36.dp))
    }
}

@Composable
private fun BigValue(label: String, value: String, modifier: Modifier) {
    val s = LocalDeckStyle.current
    Column(modifier,Arrangement.Center) {
        FitText(label,max = 16.sp,color = s.colors.inkDim)
        FitText(value,max = 32.sp,color = s.colors.accent,font = s.display,weight = FontWeight.Bold)
    }
}

@Composable
fun PilotScreen(frame: State<DeckState>) {
    val str = LocalStrings.current
    val p = frame.select { it.pilot }.value
    if (p == null) {
        Empty(str.pilotEmpty)
        return
    }
    val full = Modifier.fillMaxWidth()
    when (LocalForm.current) {
        Form.Wide -> Column(Modifier.fillMaxSize(),gutter) {
            Row(Modifier.height(170.dp),gutter) {
                Vitals(p,Modifier.weight(2.05f).fillMaxHeight())
                Person(p,Modifier.weight(1f).fillMaxHeight())
            }
            Row(Modifier.weight(1f),gutter) {
                Surroundings(p,Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f),gutter) {
                    Whereabouts(p,full.weight(1f))
                    Account(p,full)
                }
                Job(p.contract,Modifier.weight(1.18f).fillMaxHeight())
            }
        }
        Form.Tall -> Column(Modifier.fillMaxSize(),gutter) {
            Vitals(p,full.height(190.dp))
            Row(Modifier.weight(1f),gutter) {
                Surroundings(p,Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f),gutter) {
                    Person(p,full.height(170.dp))
                    Whereabouts(p,full.weight(1f))
                }
            }
            Account(p,full)
            Job(p.contract,full.weight(.8f))
        }
        Form.Phone -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),gutter) {
            Vitals(p,full.height(138.dp))
            Person(p,full.height(148.dp))
            Whereabouts(p,full.height(164.dp))
            Surroundings(p,full.height(214.dp))
            Account(p,full)
            Job(p.contract,full.height(230.dp))
        }
        Form.Strip -> Row(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),gutter) {
            Column(Modifier.weight(1f),gutter) {
                Vitals(p,full.height(138.dp))
                Surroundings(p,full.height(214.dp))
                Account(p,full)
            }
            Column(Modifier.weight(1f),gutter) {
                Person(p,full.height(148.dp))
                Whereabouts(p,full.height(164.dp))
                Job(p.contract,full.height(230.dp))
            }
        }
    }
}

@Composable
private fun Vitals(p: Pilot, modifier: Modifier) {
    val str = LocalStrings.current
    Panel(modifier,str.vitals) {
        Row(Modifier.weight(1f).fillMaxWidth(),if (LocalForm.current.pocket) Arrangement.spacedBy(4.dp) else gutter) {
            VitalDial(str.health,p.health,Modifier.weight(1f))
            VitalDial(str.oxygen,p.oxygen,Modifier.weight(1f))
            VitalDial(str.food,p.hunger,Modifier.weight(1f))
            VitalDial(str.water,p.thirst,Modifier.weight(1f))
        }
    }
}

@Composable
private fun Person(p: Pilot, modifier: Modifier) {
    val str = LocalStrings.current
    Panel(modifier,p.name.takeIf { it.isNotBlank() } ?: str.navPilot) {
        Fact(str.now,str.situation(p.situation),Modifier.height(34.dp))
        Row(Modifier.weight(1f),gutter,Alignment.CenterVertically) {
            BigValue(str.pulse,"${p.heartRate.toInt()} ${str.beatsPerMinute}",Modifier.weight(1f))
            BigValue(str.bodyTemperature,str.temperatureValue(p.bodyTemperature.current),Modifier.weight(1f))
        }
    }
}

@Composable
private fun Surroundings(p: Pilot, modifier: Modifier) {
    val str = LocalStrings.current
    val c = LocalDeckStyle.current.colors
    Panel(modifier,str.surroundings) {
        val row = Modifier.weight(1f)
        Fact(str.air,if (p.breathable) str.airBreathable else str.airNeedsHelmet,row,if (p.breathable) c.ok else c.warning)
        Fact(str.temperature,str.temperatureValue(p.outsideTemperature),row)
        Fact(str.pressure,"${str.decimal(p.pressure)} ${str.atmospheres}",row)
        Fact(str.gravity,str.gravityValue(p.gravity),row)
        Fact(str.radiation,str.decimal(p.radiation),row)
    }
}

@Composable
private fun Whereabouts(p: Pilot, modifier: Modifier) {
    val str = LocalStrings.current
    val c = LocalDeckStyle.current.colors
    Panel(modifier,str.place) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),Arrangement.spacedBy(9.dp)) {
            if (p.location.isEmpty()) DeckText(str.placeUnknown,color = c.inkDim)
            p.location.forEachIndexed { i, name ->
                val here = i == p.location.lastIndex
                FitText((if (i > 0) "↳  " else "") + name,Modifier.padding(start = (i.coerceAtMost(5)*12).dp),
                    if (here) 25.sp else 18.sp,if (here) c.accent else c.inkDim,lines = 2)
            }
            p.jurisdiction?.let { FitText(it,max = 16.sp) }
            if (p.armistice) DeckText(str.armistice,color = c.ok)
        }
    }
}

@Composable
private fun Account(p: Pilot, modifier: Modifier) {
    val str = LocalStrings.current
    val c = LocalDeckStyle.current.colors
    Panel(modifier) {
        BigValue(str.balance,str.credits(p.credits),Modifier.fillMaxWidth())
        Fact(str.crime,p.crimeStat.toString(),Modifier.height(36.dp),if (p.crimeStat > 0) c.warning else c.ink)
    }
}

@Composable
private fun Job(job: Contract?, modifier: Modifier) {
    val str = LocalStrings.current
    val c = LocalDeckStyle.current.colors
    Panel(modifier,str.contract) {
        if (job == null) {
            Box(Modifier.fillMaxWidth().weight(1f),Alignment.Center) {
                DeckText(str.contractEmpty,size = 19.sp,color = c.inkDim,lines = 5,align = TextAlign.Center)
            }
        } else {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),gutter) {
                DeckText(job.title,size = 24.sp,weight = FontWeight.Bold,lines = Int.MAX_VALUE)
                if (job.giver.isNotBlank()) DeckText(job.giver,color = c.inkDim,lines = Int.MAX_VALUE)
                job.objective?.let {
                    DeckText(it,Modifier.fillMaxWidth().background(c.track.copy(.47f)).padding(15.dp),
                        size = 19.sp,lines = Int.MAX_VALUE)
                }
            }
            if (job.total > 0) GaugeRow(str.objectivesDone,job.done/job.total.toFloat(),
                str.progress(job.done,job.total),Modifier.height(60.dp))
        }
    }
}

@Composable
private fun VitalDial(label: String, vital: Vital, modifier: Modifier) {
    val c = LocalDeckStyle.current.colors
    val ratio = vital.ratio
    val ink = when {
        ratio < .15f -> c.warning
        ratio < .35f -> c.caution
        else -> c.accent
    }
    Box(modifier.fillMaxHeight().drawBehind {
        val r = size.minDimension*.46f
        val top = center-Offset(r,r)
        val span = Size(2*r,2*r)
        val pen = Stroke(6.dp.toPx())
        drawArc(c.track,140f,260f,false,top,span,style = pen)
        drawArc(ink,140f,260f*ratio,false,top,span,style = pen)
    },Alignment.Center) {
        FitText(LocalStrings.current.percent(ratio),Modifier.widthIn(max = 80.dp),if (LocalForm.current.pocket) 18.sp else 25.sp,ink,
            weight = FontWeight.Bold,align = TextAlign.Center)
        FitText(label,Modifier.align(Alignment.BottomCenter),16.sp)
    }
}
