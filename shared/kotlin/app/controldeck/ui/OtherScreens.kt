package app.controldeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.controldeck.DeckViewModel
import app.controldeck.model.DeckAction
import app.controldeck.model.DeckState
import app.controldeck.model.LinkPhase
import app.controldeck.style.*
import app.controldeck.text.Language
import app.controldeck.text.LocalStrings

internal val gutter = Arrangement.spacedBy(12.dp)

@Composable
internal fun Empty(text: String) {
    val s = LocalDeckStyle.current
    Row(Modifier.fillMaxSize(),Arrangement.Center,Alignment.CenterVertically) {
        Instrument(s,Modifier.size(256.dp))
        Spacer(Modifier.width(36.dp))
        DeckText(text, Modifier.width(490.dp), size = 22.sp, color = s.colors.inkDim, lines = 6)
    }
}

@Composable
fun ActionsScreen(model: DeckViewModel) {
    val str = LocalStrings.current
    val actions by model.actions.collectAsStateWithLifecycle()
    val pins by model.pins.collectAsStateWithLifecycle()
    val s = LocalDeckStyle.current
    val c = s.colors
    if (actions.isEmpty()) {
        Empty(str.actionsEmpty)
        return
    }
    val groups = remember(actions) { actions.groupBy { it.category } }
    val categories = remember(groups) {
        groups.keys.sortedBy { when (it) {
            "spaceship_movement" -> 0
            "spaceship_power" -> 1
            "spaceship_general" -> 2
            "player_emotes" -> 4
            else -> 3
        } }
    }
    var chosen by rememberSaveable { mutableStateOf(categories.first()) }
    val selected = chosen.takeIf { it in groups } ?: categories.first()
    val commands = groups.getValue(selected)
    Row(Modifier.fillMaxSize(), gutter) {
        // Nine rows keep all eighteen categories visible, even when the command list scrolls.
        Column(Modifier.width(310.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
            Arrangement.spacedBy(6.dp)) {
            categories.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().height(57.dp), Arrangement.spacedBy(6.dp)) {
                    pair.forEach { id ->
                        val active = selected == id
                        val shape = s.silhouette(.55f)
                        Box(Modifier.weight(1f).fillMaxHeight().clip(shape)
                            .surface(s, if (active) Surface.LitKey else Surface.Key)
                            .clickable(role = Role.Tab) { chosen = id }.padding(horizontal = 6.dp),
                            Alignment.Center) {
                            FitText(ActionNames.category(id, str), max = 17.sp,
                                color = if (active) c.onAccent else c.ink, lines = 2,
                                font = DeckFonts.SofiaSemiCondensed, align = TextAlign.Center)
                        }
                    }
                }
            }
        }
        Panel(Modifier.weight(1f).fillMaxHeight(), padding = 10.dp) {
            Section("${ActionNames.category(selected, str)}   ·   ${commands.size}")
            Spacer(Modifier.height(10.dp))
            key(selected) {
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items((commands.size + 1) / 2, key = { commands[it * 2].id }) { row ->
                        Row(Modifier.fillMaxWidth().height(94.dp), Arrangement.spacedBy(9.dp)) {
                            for (i in row * 2 until minOf(row * 2 + 2, commands.size)) {
                                val action = commands[i]
                                ActionCard(action, pins.any { it.id == action.id }, model,
                                    Modifier.weight(1f).fillMaxHeight())
                            }
                        }
                    }
                }
            }
        }
        Panel(Modifier.width(264.dp).fillMaxHeight(), "${str.pinned}   ${pins.size} / 8") {
            FitText(str.pinHelp, Modifier.height(66.dp), max = 16.sp, color = c.inkDim,
                font = DeckFonts.SofiaSemiCondensed, lines = 3)
            Spacer(Modifier.height(10.dp))
            Column(Modifier.fillMaxSize(), Arrangement.spacedBy(5.dp)) {
                repeat(8) { i ->
                    val action = pins.getOrNull(i)
                    val slot = Modifier.fillMaxWidth().weight(1f)
                    if (action == null) {
                        Row(slot.background(c.ground.copy(.42f), s.silhouette(.4f)).padding(horizontal = 12.dp),
                            gutter, Alignment.CenterVertically) {
                            DeckText("${i+1}", color = c.inkDim)
                            Spacer(Modifier.weight(1f).height(1.dp).background(c.edge.copy(.52f)))
                        }
                        return@repeat
                    }
                    Row(slot.background(c.track.copy(.45f),s.silhouette(.4f))
                        .clickable(onClickLabel = str.unpin) { model.togglePin(action.id) }.padding(horizontal = 12.dp),
                        Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        DeckText("${i+1}", color = c.accent, weight = FontWeight.Bold)
                        FitText(ActionNames.label(action.id,str), Modifier.weight(1f), 17.sp, font = DeckFonts.SofiaSemiCondensed, lines = 2)
                        DeckText("★",color = c.accent,size = 20.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionCard(action: DeckAction, pinned: Boolean, model: DeckViewModel, modifier: Modifier) {
    val str = LocalStrings.current
    val c = LocalDeckStyle.current.colors
    Row(modifier.background(c.ground.copy(.54f)), verticalAlignment = Alignment.CenterVertically) {
        ActionPad(action, model, Modifier.weight(1f).fillMaxHeight())
        Box(Modifier.width(50.dp).fillMaxHeight().clickable(
            role = Role.Button,
            onClickLabel = if (pinned) str.unpin else str.pin,
            onClick = { model.togglePin(action.id) },
        ), Alignment.Center) {
            DeckText(if (pinned) "★" else "☆", size = 25.sp, color = if (pinned) c.accent else c.inkDim)
        }
    }
}

@Composable
fun StyleScreen(model: DeckViewModel, choose: (DeckStyle) -> Unit) {
    val str = LocalStrings.current
    val settings by model.settings.collectAsStateWithLifecycle()
    val s = LocalDeckStyle.current
    Column(Modifier.fillMaxSize(),gutter) {
        Row(Modifier.height(58.dp), gutter, Alignment.CenterVertically) {
            DeckButton(str.followShip,{ model.setAutoStyle(!settings.autoStyle) },
                Modifier.width(218.dp).fillMaxHeight(),on = settings.autoStyle)
            DeckText(if (settings.autoStyle) str.followShipOn else str.followShipOff,
                Modifier.weight(1f), size = 16.sp,color = s.colors.inkDim, lines = 2)
        }
        // Two complete shelves leave all makers one press away.
        DeckStyles.all.chunked(7).forEach { shelf ->
            Row(Modifier.weight(1f).fillMaxWidth(),Arrangement.spacedBy(9.dp)) {
                shelf.forEach { style ->
                    StyleCard(style,style == s,Modifier.weight(1f).fillMaxHeight()) { choose(style) }
                }
            }
        }
    }
}

@Composable
private fun StyleCard(style: DeckStyle, selected: Boolean, modifier: Modifier, onClick: () -> Unit) =
    CompositionLocalProvider(LocalDeckStyle provides style) {
        val c = style.colors
        val shape = style.silhouette(.75f)
        Column(modifier.clip(shape).deckBackdrop(style)
            .border(if (selected) 3.dp else 1.dp,if (selected) c.accent else c.edge,shape)
            .clickable(role = Role.Button,onClick = onClick).padding(horizontal = 7.dp,vertical = 13.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Instrument(style,Modifier.fillMaxWidth().weight(1f))
            Box(Modifier.height(58.dp).fillMaxWidth(),Alignment.Center) {
                FitText(style.title,max = 18.sp,font = style.body,weight = FontWeight.Bold,lines = 2,align = TextAlign.Center)
            }
            if (selected) FitText("✓ ${LocalStrings.current.currentStyle}",max = 15.sp,color = c.accent)
            else Row(Modifier.height(18.dp),Arrangement.spacedBy(4.dp),Alignment.CenterVertically) {
                listOf(c.edge,c.secondary,c.accent).forEach { Spacer(Modifier.size(21.dp,4.dp).background(it)) }
            }
        }
    }

@Composable
fun LinkScreen(frame: State<DeckState>, model: DeckViewModel) {
    val str = LocalStrings.current
    val settings by model.settings.collectAsStateWithLifecycle()
    val link by frame.select { it.link }
    val s = LocalDeckStyle.current
    val c = s.colors
    val draft = remember(settings.passphrase) { TextFieldState(settings.passphrase) }
    val focus = LocalFocusManager.current
    // The keyboard covers the Connect key, so its own Done key connects too, and both put it away.
    val connect = {
        focus.clearFocus()
        model.setPassphrase(draft.text.toString())
        model.retry()
    }
    BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
        val height = maxOf(maxHeight, 568.dp)
        Row(Modifier.fillMaxSize(),gutter) {
            Column(Modifier.weight(1.2f).verticalScroll(rememberScrollState()).height(height),gutter) {
                Panel(Modifier.fillMaxWidth().weight(1f),str.connectTitle,padding = 20.dp) {
                    (if (model.browser) str.browserSteps else str.connectSteps).forEachIndexed { i, t ->
                        Row(Modifier.fillMaxWidth().weight(1f).padding(vertical = 4.dp),gutter,Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).background(c.track,s.silhouette(.5f)),Alignment.Center) {
                                DeckText("${i+1}",size = 21.sp,color = c.accent,weight = FontWeight.Bold)
                            }
                            DeckText(t,Modifier.weight(1f),size = 18.sp,lines = 4)
                        }
                    }
                }
                Panel(Modifier.fillMaxWidth(),padding = 18.dp) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                        FitText(str.connection,Modifier.weight(1f),19.sp,c.accent)
                        Box(Modifier.width(196.dp)) { LinkBadge(link) }
                    }
                    Spacer(Modifier.height(10.dp))
                    BasicSecureTextField(draft,
                        Modifier.fillMaxWidth().height(58.dp).background(c.ground,s.silhouette(.5f))
                            .border(1.dp,c.accent,s.silhouette(.5f)).padding(horizontal = 16.dp),
                        textStyle = TextStyle(color = c.ink,fontSize = 20.sp,fontFamily = s.body),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password,autoCorrectEnabled = false,imeAction = ImeAction.Done),
                        onKeyboardAction = { connect() },
                        decorator = { field ->
                            Box(Modifier.fillMaxSize(),Alignment.CenterStart) {
                                if (draft.text.isEmpty()) DeckText(if (model.browser) str.accessKey else str.passphrase,size = 18.sp,color = c.inkDim)
                                field()
                            }
                        })
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.height(64.dp),gutter) {
                        DeckButton(str.connect,connect,
                            Modifier.weight(1f).fillMaxHeight(),on = !settings.demo && link == LinkPhase.Live)
                        DeckButton(str.demo,{ model.setDemo(true) },Modifier.weight(1f).fillMaxHeight(),on = settings.demo)
                    }
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).height(height),gutter) {
                Panel(Modifier.fillMaxWidth(),str.language,18.dp) {
                    Row(Modifier.height(58.dp),gutter) {
                        Language.entries.forEach {
                            DeckButton(it.label,{ model.setLanguage(it) },Modifier.weight(1f).fillMaxHeight(),on = settings.language == it)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    KeySurface(Modifier.fillMaxWidth().height(52.dp), settings.effects,
                        input = { source -> Modifier.toggleable(settings.effects, interactionSource = source,
                            indication = null, role = Role.Switch, onValueChange = model::setEffects) }) { ink ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), gutter, Alignment.CenterVertically) {
                            DeckText(str.effects, Modifier.weight(1f), size = 17.sp, color = ink)
                            DeckText(if (settings.effects) str.on else str.off, color = ink, weight = FontWeight.Bold)
                        }
                    }
                }
                Panel(Modifier.fillMaxWidth().weight(1f),str.aboutTitle,20.dp) {
                    Spacer(Modifier.weight(.6f))
                    DeckText(str.aboutControl,size = 19.sp,lines = Int.MAX_VALUE)
                    Spacer(Modifier.weight(1f))
                    DeckText(if (model.browser) str.aboutBrowserData else str.aboutData,size = 19.sp,lines = Int.MAX_VALUE)
                    Spacer(Modifier.weight(1f))
                    DeckText(str.aboutUnofficial,Modifier.fillMaxWidth().background(c.track.copy(.46f),s.silhouette(.55f)).padding(15.dp),
                        size = 16.sp,color = c.inkDim,lines = Int.MAX_VALUE)
                }
            }
        }
    }
}
