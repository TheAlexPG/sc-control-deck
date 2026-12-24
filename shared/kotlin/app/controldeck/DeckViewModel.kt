package app.controldeck

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.controldeck.model.*
import app.controldeck.style.StyleMatch
import app.controldeck.telemetry.DemoFlight
import app.controldeck.telemetry.GameLink
import app.controldeck.telemetry.GameService
import app.controldeck.telemetry.SeatWatch
import app.controldeck.telemetry.ThreatTracker
import app.controldeck.text.Language
import app.controldeck.text.GameGlossary
import app.controldeck.ui.ActionNames
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class Settings(val passphrase: String, val demo: Boolean, val autoStyle: Boolean, val styleId: String, val pins: List<String>?, val language: Language, val effects: Boolean = true)

data class PressNote(val actionId: String, val result: PressResult)

/** What the optional game-localization import currently has loaded. */
data class GlossaryStatus(val fileName: String = "", val terms: Int = 0, val needsEnglish: Boolean = false)

/** Where the settings are kept: the app's preferences on the tablet, localStorage in the browser. */
interface Store {
    fun read(key: String): String?
    fun write(values: Map<String, String>)
}

/** [browser] is true on the page served by Control Deck Link, where the secret is its access key. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeckViewModel(private val store: Store, game: GameService, val browser: Boolean = false) : ViewModel() {
    private val link = GameLink(game)

    val settings = MutableStateFlow(
        Settings(
            passphrase = store.read("passphrase").orEmpty(),
            demo = store.read("demo") != "false",
            autoStyle = store.read("autoStyle") != "false",
            styleId = store.read("styleId") ?: "rsi",
            pins = store.read("pins")?.split(',')?.filter { it.isNotBlank() },
            language = Language.of(store.read("language")),
            effects = store.read("effects") != "false",
        ),
    )
    private val reconnect = MutableStateFlow(0)
    val actions = MutableStateFlow<List<DeckAction>>(emptyList())
    val note = MutableStateFlow<PressNote?>(null)
    private val glossary = MutableStateFlow(GameGlossary.Empty)
    val glossaryStatus = MutableStateFlow(GlossaryStatus())
    /** Android installs these callbacks; the browser deck has no local game files. */
    var chooseGlossary: (() -> Unit)? = null
    var forgetGlossary: (() -> Unit)? = null
    private var noteJob: Job? = null

    private val rawStates: Flow<DeckState> = combine(settings.map { it.demo to it.passphrase }.distinctUntilChanged(), reconnect) { s, _ -> s }
        .flatMapLatest { (demo, passphrase) ->
            actions.value = if (demo) DemoFlight.actions else emptyList()
            val threats = ThreatTracker()
            val states = if (demo) DemoFlight.states({ settings.value.styleId }, { settings.value.language.strings }) else link.stream(passphrase)
            states.map { it.copy(threats = threats.next(it.ship.takeIf { _ -> it.link == LinkPhase.Live || demo }, uptime())) }
        }
        .onEach(::onState)
    val state: StateFlow<DeckState> = combine(rawStates, glossary) { s, g -> g.localize(s) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(2_000), DeckState())

    val pins: StateFlow<List<DeckAction>> = combine(actions, settings) { list, s ->
        val byId = list.associateBy { it.id }
        (s.pins ?: ActionNames.defaultPins(list.map { it.id })).mapNotNull { byId[it] }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(2_000), emptyList())

    /** Boarding or leaving a ship in the game, for the deck to change screens. */
    val seat = MutableSharedFlow<SeatWatch.Change>(extraBufferCapacity = 1)
    private val seatWatch = SeatWatch()
    private var askedForActions = -10_000L

    private fun onState(state: DeckState) {
        seatWatch.next(state, uptime())?.let(seat::tryEmit)
        if (state.link == LinkPhase.Live) {
            val ship = state.ship
            val s = settings.value
            if (ship != null && s.autoStyle) {
                val id = StyleMatch.idFor(ship.className, ship.manufacturer)
                if (id != null && id != s.styleId) update { copy(styleId = id) }
            }
            if (actions.value.isEmpty()) loadActions()
        } else if (state.link == LinkPhase.GameNotReachable) {
            actions.value = emptyList()
        }
    }

    /** Actions are off by default in the game, so keep asking now and then until the list arrives. */
    private fun loadActions() {
        val now = uptime()
        if (now - askedForActions < 5_000) return
        askedForActions = now
        viewModelScope.launch {
            runCatching { link.actions(settings.value.passphrase) }.onSuccess { if (!settings.value.demo) actions.value = it }
        }
    }

    fun press(action: DeckAction, long: Boolean) {
        viewModelScope.launch {
            val hold = if (long && action.holdable) 1_500 else null
            val result = if (settings.value.demo) PressResult.DemoOnly else link.trigger(settings.value.passphrase, action.id, hold)
            show(PressNote(action.id, result))
        }
    }

    fun warnHold(action: DeckAction) = show(PressNote(action.id, PressResult.HoldToConfirm))

    private fun show(n: PressNote) {
        note.value = n
        noteJob?.cancel()
        noteJob = viewModelScope.launch { delay(1_600); note.value = null }
    }

    fun chooseStyle(id: String) = update { copy(styleId = id, autoStyle = false) }
    fun setEffects(on: Boolean) = update { copy(effects = on) }
    fun setLanguage(language: Language) = update { copy(language = language) }
    fun setAutoStyle(on: Boolean) = update { copy(autoStyle = on) }
    fun setDemo(on: Boolean) = update { copy(demo = on) }
    fun setPassphrase(value: String) = update { copy(passphrase = value.trim(), demo = false) }
    fun retry() = reconnect.update { it + 1 }

    /** Android calls this after parsing english/global.ini plus a localized global.ini. */
    fun setGlossary(value: GameGlossary, label: String) {
        glossary.value = value
        glossaryStatus.value = GlossaryStatus(label, value.size)
    }

    /** A localized file was chosen, but the English reference is still missing. */
    fun glossaryNeedsEnglish(label: String) {
        glossary.value = GameGlossary.Empty
        glossaryStatus.value = GlossaryStatus(label, 0, needsEnglish = true)
    }

    fun forgetLanguage() {
        glossary.value = GameGlossary.Empty
        glossaryStatus.value = GlossaryStatus()
        forgetGlossary?.invoke()
    }

    fun togglePin(id: String) {
        val now = pins.value.map { it.id }
        update { copy(pins = if (id in now) now - id else (now + id).takeLast(8)) }
    }

    private fun update(change: Settings.() -> Settings) {
        val s = settings.updateAndGet { it.change() }
        store.write(
            buildMap {
                put("passphrase", s.passphrase)
                put("demo", s.demo.toString())
                put("autoStyle", s.autoStyle.toString())
                put("styleId", s.styleId)
                put("language", s.language.tag)
                put("effects", s.effects.toString())
                if (s.pins != null) put("pins", s.pins.joinToString(","))
            },
        )
    }
}
