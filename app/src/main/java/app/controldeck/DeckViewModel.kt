package app.controldeck

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.controldeck.model.*
import app.controldeck.style.StyleMatch
import app.controldeck.telemetry.DemoFlight
import app.controldeck.telemetry.GameLink
import app.controldeck.telemetry.SeatWatch
import app.controldeck.telemetry.ThreatTracker
import app.controldeck.text.Language
import app.controldeck.ui.ActionNames
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class Settings(val passphrase: String, val demo: Boolean, val autoStyle: Boolean, val styleId: String, val pins: List<String>?, val language: Language, val effects: Boolean = true)

data class PressNote(val actionId: String, val result: PressResult)

@OptIn(ExperimentalCoroutinesApi::class)
class DeckViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("deck", Context.MODE_PRIVATE)
    private val link = GameLink()

    val settings = MutableStateFlow(
        Settings(
            passphrase = prefs.getString("passphrase", "").orEmpty(),
            demo = prefs.getBoolean("demo", true),
            autoStyle = prefs.getBoolean("autoStyle", true),
            styleId = prefs.getString("styleId", "rsi").orEmpty(),
            pins = prefs.getString("pins", null)?.split(',')?.filter { it.isNotBlank() },
            language = Language.of(prefs.getString("language", null)),
            effects = prefs.getBoolean("effects", true),
        ),
    )
    private val reconnect = MutableStateFlow(0)
    val actions = MutableStateFlow<List<DeckAction>>(emptyList())
    val note = MutableStateFlow<PressNote?>(null)
    private var noteJob: Job? = null

    val state: StateFlow<DeckState> = combine(settings.map { it.demo to it.passphrase }.distinctUntilChanged(), reconnect) { s, _ -> s }
        .flatMapLatest { (demo, passphrase) ->
            actions.value = if (demo) DemoFlight.actions else emptyList()
            val threats = ThreatTracker()
            val states = if (demo) DemoFlight.states({ settings.value.styleId }, { settings.value.language.strings }) else link.stream(passphrase)
            states.map { it.copy(threats = threats.next(it.ship.takeIf { _ -> it.link == LinkPhase.Live || demo }, SystemClock.elapsedRealtime())) }
        }
        .onEach(::onState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(2_000), DeckState())

    val pins: StateFlow<List<DeckAction>> = combine(actions, settings) { list, s ->
        val byId = list.associateBy { it.id }
        (s.pins ?: ActionNames.defaultPins(list.map { it.id })).mapNotNull { byId[it] }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(2_000), emptyList())

    /** Boarding or leaving a ship in the game, for the deck to change screens. */
    val seat = MutableSharedFlow<SeatWatch.Change>(extraBufferCapacity = 1)
    private val seatWatch = SeatWatch()
    private var askedForActions = 0L

    private fun onState(state: DeckState) {
        seatWatch.next(state, SystemClock.elapsedRealtime())?.let(seat::tryEmit)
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
        val now = System.currentTimeMillis()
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

    fun togglePin(id: String) {
        val now = pins.value.map { it.id }
        update { copy(pins = if (id in now) now - id else (now + id).takeLast(8)) }
    }

    private fun update(change: Settings.() -> Settings) {
        val s = settings.updateAndGet { it.change() }
        prefs.edit {
            putString("passphrase", s.passphrase); putBoolean("demo", s.demo); putBoolean("autoStyle", s.autoStyle)
            putString("styleId", s.styleId); putString("language", s.language.tag); putBoolean("effects", s.effects); if (s.pins != null) putString("pins", s.pins.joinToString(","))
        }
    }
}
