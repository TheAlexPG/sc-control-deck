package app.controldeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.Dp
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
    if (LocalForm.current == Form.Wide) Row(Modifier.fillMaxSize(),Arrangement.Center,Alignment.CenterVertically) {
        Instrument(s,Modifier.size(256.dp))
        Spacer(Modifier.width(36.dp))
        DeckText(text, Modifier.width(490.dp), size = 22.sp, color = s.colors.inkDim, lines = 6)
    } else BesideOrBelow({ Instrument(s,it) }) {
        DeckText(text, size = if (LocalForm.current.pocket) 17.sp else 22.sp, color = s.colors.inkDim, lines = 8)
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
    // Without a panel of their own, the pinned keys are one more category.
    val pocket = LocalForm.current.pocket
    val selected = chosen.takeIf { it in groups || pocket && it == PINNED } ?: categories.first()
    val commands = if (selected == PINNED) pins else groups.getValue(selected)
    val choose = { id: String -> chosen = id }
    val title = "${if (selected == PINNED) str.pinned else ActionNames.category(selected, str)}   ·   ${commands.size}"
    when (LocalForm.current) {
        Form.Wide -> Row(Modifier.fillMaxSize(), gutter) {
            // Nine rows keep all eighteen categories visible, even when the command list scrolls.
            Column(Modifier.width(310.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                Arrangement.spacedBy(6.dp)) { CategoryKeys(categories, selected, 2, 57.dp, choose) }
            Commands(title, selected, commands, pins, 2, model, Modifier.weight(1f).fillMaxHeight())
            Pins(pins, model, 1, Modifier.width(264.dp).fillMaxHeight())
        }
        Form.Tall -> Column(Modifier.fillMaxSize(), gutter) {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) { CategoryKeys(categories, selected, 5, 50.dp, choose) }
            Commands(title, selected, commands, pins, 2, model, Modifier.fillMaxWidth().weight(1f))
            Pins(pins, model, 2, Modifier.fillMaxWidth().height(286.dp))
        }
        Form.Phone -> Column(Modifier.fillMaxSize(), Arrangement.spacedBy(7.dp)) {
            LazyRow(Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf(PINNED) + categories) { id ->
                    CategoryKey(id, selected == id, Modifier.width(116.dp).fillMaxHeight(), choose)
                }
            }
            Commands(title, selected, commands, pins, 1, model, Modifier.fillMaxWidth().weight(1f))
        }
        Form.Strip -> Row(Modifier.fillMaxSize(), Arrangement.spacedBy(7.dp)) {
            Column(Modifier.width(150.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                Arrangement.spacedBy(6.dp)) { CategoryKeys(listOf(PINNED) + categories, selected, 1, 46.dp, choose) }
            Commands(title, selected, commands, pins, 2, model, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

private const val PINNED = "pinned"

@Composable
private fun CategoryKeys(ids: List<String>, selected: String, columns: Int, height: Dp, choose: (String) -> Unit) {
    ids.chunked(columns).forEach { row ->
        Row(Modifier.fillMaxWidth().height(height), Arrangement.spacedBy(6.dp)) {
            row.forEach { CategoryKey(it, selected == it, Modifier.weight(1f).fillMaxHeight(), choose) }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun CategoryKey(id: String, active: Boolean, modifier: Modifier, choose: (String) -> Unit) {
    val s = LocalDeckStyle.current
    val str = LocalStrings.current
    Box(modifier.clip(s.silhouette(.55f)).surface(s, if (active) Surface.LitKey else Surface.Key)
        .clickable(role = Role.Tab) { choose(id) }.padding(horizontal = 6.dp), Alignment.Center) {
        FitText(if (id == PINNED) "★ ${str.pinned}" else ActionNames.category(id, str),
            max = if (LocalForm.current.pocket) 15.sp else 17.sp,
            color = if (active) s.colors.onAccent else s.colors.ink, lines = 2,
            font = DeckFonts.SofiaSemiCondensed, align = TextAlign.Center)
    }
}

@Composable
private fun Commands(
    title: String, selected: String, commands: List<DeckAction>, pins: List<DeckAction>, columns: Int,
    model: DeckViewModel, modifier: Modifier,
) {
    val height = if (LocalForm.current.pocket) 64.dp else 94.dp
    Panel(modifier, padding = 10.dp) {
        Section(title)
        Spacer(Modifier.height(10.dp))
        key(selected) {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items((commands.size + columns - 1) / columns, key = { commands[it * columns].id }) { row ->
                    Row(Modifier.fillMaxWidth().height(height), Arrangement.spacedBy(9.dp)) {
                        for (i in row * columns until minOf(row * columns + columns, commands.size)) {
                            val action = commands[i]
                            ActionCard(action, pins.any { it.id == action.id }, model,
                                Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            }
        }
    }
}

/** Eight numbered places, filled from the top. */
@Composable
private fun Pins(pins: List<DeckAction>, model: DeckViewModel, columns: Int, modifier: Modifier) {
    val str = LocalStrings.current
    val s = LocalDeckStyle.current
    val c = s.colors
    Panel(modifier, "${str.pinned}   ${pins.size} / 8") {
        FitText(str.pinHelp, if (columns == 1) Modifier.height(66.dp) else Modifier, max = 16.sp, color = c.inkDim,
            font = DeckFonts.SofiaSemiCondensed, lines = 3)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
            repeat(columns) { column ->
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(5.dp)) {
                    repeat(8 / columns) { row ->
                        val i = column * 8 / columns + row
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
    val form = LocalForm.current
    Column(Modifier.fillMaxSize(),gutter) {
        Row(Modifier.height(if (form.pocket) 48.dp else 58.dp), gutter, Alignment.CenterVertically) {
            DeckButton(str.followShip,{ model.setAutoStyle(!settings.autoStyle) },
                Modifier.width(if (form == Form.Phone) 132.dp else 218.dp).fillMaxHeight(),on = settings.autoStyle)
            FitText(if (settings.autoStyle) str.followShipOn else str.followShipOff,
                Modifier.weight(1f), max = 16.sp,color = s.colors.inkDim, weight = FontWeight.Medium, lines = 3)
        }
        // Complete shelves leave all makers one press away. A phone scrolls through them.
        val columns = when (form) { Form.Wide -> 7; Form.Tall -> 4; Form.Phone -> 2; Form.Strip -> 5 }
        val room = if (form.pocket) Modifier.weight(1f).verticalScroll(rememberScrollState()) else Modifier.weight(1f)
        Column(room,gutter) {
            DeckStyles.all.chunked(columns).forEach { shelf ->
                Row((if (form.pocket) Modifier.height(196.dp) else Modifier.weight(1f)).fillMaxWidth(),Arrangement.spacedBy(9.dp)) {
                    shelf.forEach { style ->
                        StyleCard(style,style == s,Modifier.weight(1f).fillMaxHeight()) { choose(style) }
                    }
                    repeat(columns - shelf.size) { Spacer(Modifier.weight(1f)) }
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
    val steps = @Composable { modifier: Modifier, fill: Boolean ->
        Panel(modifier,str.connectTitle,padding = 20.dp) {
            (if (model.browser) str.browserSteps else str.connectSteps).forEachIndexed { i, t ->
                Row(Modifier.fillMaxWidth().then(if (fill) Modifier.weight(1f) else Modifier).padding(vertical = 4.dp),gutter,Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).background(c.track,s.silhouette(.5f)),Alignment.Center) {
                        DeckText("${i+1}",size = 21.sp,color = c.accent,weight = FontWeight.Bold)
                    }
                    DeckText(t,Modifier.weight(1f),size = if (fill) 18.sp else 16.sp,lines = if (fill) 4 else 8)
                }
            }
        }
    }
    val connection = @Composable { modifier: Modifier ->
        Panel(modifier,padding = 18.dp) {
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                FitText(str.connection,Modifier.weight(1f),19.sp,c.accent)
                Box(Modifier.width(if (LocalForm.current.pocket) 150.dp else 196.dp)) { LinkBadge(link) }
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
    val preferences = @Composable { modifier: Modifier ->
        Panel(modifier,str.language,18.dp) {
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
            if (!model.browser && model.chooseGlossary != null) {
                val glossary by model.glossaryStatus.collectAsStateWithLifecycle()
                Spacer(Modifier.height(14.dp))
                DeckText(str.gameLanguage, size = 16.sp, color = c.accent, weight = FontWeight.Bold)
                Spacer(Modifier.height(5.dp))
                DeckText(
                    if (glossary.terms > 0) str.gameLanguageReady(glossary.fileName, glossary.terms)
                    else if (glossary.needsEnglish) str.gameLanguageChooseEnglish
                    else str.gameLanguageMissing,
                    Modifier.fillMaxWidth(), size = 15.sp, color = c.inkDim, lines = 5,
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.height(48.dp), gutter) {
                    DeckButton(
                        if (glossary.needsEnglish) str.gameLanguageChooseEnglish else str.gameLanguageChoose,
                        { model.chooseGlossary?.invoke() },
                        Modifier.weight(1f).fillMaxHeight(),
                    )
                    if (glossary.terms > 0 || glossary.needsEnglish) {
                        DeckButton(str.gameLanguageClear, model::forgetLanguage, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
    }
    val about = @Composable { modifier: Modifier, fill: Boolean ->
        Panel(modifier,str.aboutTitle,20.dp) {
            val size = if (fill) 19.sp else 16.sp
            Spacer(if (fill) Modifier.weight(.6f) else Modifier)
            DeckText(str.aboutControl,size = size,lines = Int.MAX_VALUE)
            Spacer(if (fill) Modifier.weight(1f) else Modifier.height(14.dp))
            DeckText(if (model.browser) str.aboutBrowserData else str.aboutData,size = size,lines = Int.MAX_VALUE)
            Spacer(if (fill) Modifier.weight(1f) else Modifier.height(14.dp))
            DeckText(str.aboutUnofficial,Modifier.fillMaxWidth().background(c.track.copy(.46f),s.silhouette(.55f)).padding(15.dp),
                size = 16.sp,color = c.inkDim,lines = Int.MAX_VALUE)
        }
    }
    val full = Modifier.fillMaxWidth()
    BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
        val room = maxHeight
        when (LocalForm.current) {
            Form.Wide -> Row(Modifier.fillMaxSize(),gutter) {
                val height = maxOf(room, 568.dp)
                Column(Modifier.weight(1.2f).verticalScroll(rememberScrollState()).height(height),gutter) {
                    steps(full.weight(1f),true)
                    connection(full)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).height(height),gutter) {
                    preferences(full)
                    about(full.weight(1f),true)
                }
            }
            Form.Tall -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).height(maxOf(room, 900.dp)),gutter) {
                steps(full.weight(1f),true)
                connection(full)
                preferences(full)
                about(full.weight(1.1f),true)
            }
            Form.Phone -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),gutter) {
                connection(full)
                steps(full,false)
                preferences(full)
                about(full,false)
            }
            Form.Strip -> Row(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),gutter) {
                Column(Modifier.weight(1.1f),gutter) {
                    connection(full)
                    steps(full,false)
                }
                Column(Modifier.weight(1f),gutter) {
                    preferences(full)
                    about(full,false)
                }
            }
        }
    }
}
