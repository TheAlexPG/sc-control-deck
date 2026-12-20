package app.controldeck.ui

import androidx.compose.runtime.*
import app.controldeck.style.*
import app.controldeck.style.HeroKind.*
import app.controldeck.telemetry.SeatWatch

internal enum class Passage { Board, Leave, Material, Tab, Fade }

internal class Scene(val screen: Screen, val style: DeckStyle) {
    val surfaces = SurfaceBatch()
}

/** A new navigation intent replaces the previous clock. No delayed callback selects a tab. */
internal class DeckNavigation(screen: Screen, style: DeckStyle) {
    var current by mutableStateOf(Scene(screen, style))
        private set
    var motion by mutableStateOf<DeckMotion?>(null)
        private set
    private var preview = false
    var effects = true

    fun seat(change: SeatWatch.Change, style: DeckStyle) {
        if (current.screen != Screen.Pilot && current.screen != Screen.Flight) return
        if (change == SeatWatch.Change.Boarded) {
            preview = false
            move(Screen.Flight, style, Passage.Board)
        } else if (current.screen == Screen.Flight) {
            move(Screen.Pilot, style, Passage.Leave)
        }
    }

    fun tab(screen: Screen) {
        if (current.screen == screen) {
            motion = null
            return
        }
        val board = screen == Screen.Flight && preview
        if (board) preview = false
        move(screen, current.style, if (board) Passage.Board else Passage.Tab)
    }

    fun style(style: DeckStyle, picked: Boolean = false) {
        if (picked) preview = true
        if (current.style == style) return
        // The model emits the seat event and follows the manufacturer in the same sample.
        val boarding = motion?.passage == Passage.Board
        move(current.screen, style, if (boarding) Passage.Board else Passage.Material)
    }

    private fun move(screen: Screen, style: DeckStyle, passage: Passage) {
        val previous = motion?.takeIf { it.fraction == 0f }?.from ?: current
        current = Scene(screen, style)
        motion = DeckMotion(previous, style.hero, if (effects) passage else Passage.Fade)
    }

    fun finish(clock: DeckMotion?) {
        if (motion === clock) motion = null
    }
}

internal fun Float.ramp(start: Float, end: Float) = ((this - start) / (end - start)).coerceIn(0f, 1f)

internal fun Float.ease(start: Float, end: Float): Float {
    val x = ramp(start, end)
    return x * x * (3f - 2f*x)
}

internal val HeroKind.boardMillis get() = when (this) {
    Visor -> 1420
    Crystal -> 1510
    Armour -> 1680
    Orbit -> 1760
    Jaws -> 1790
    Nacelle -> 1820
    Carrier -> 1860
    Cargo -> 1880
    Binnacle -> 1910
    Porcelain -> 1960
    Tool -> 1990
    Seed -> 2020
    Filigree -> 2080
    Salvage -> 2140
}

@Stable
internal class DeckMotion(val from: Scene, val kind: HeroKind, val passage: Passage) {
    var fraction by mutableFloatStateOf(0f)
    val duration = when (passage) {
        Passage.Board -> kind.boardMillis
        Passage.Leave -> kind.boardMillis * 2 / 5 + 32
        Passage.Tab -> 155
        Passage.Material -> 360
        Passage.Fade -> 200
    }

    // Run just the instrument portion backwards on exit, overlapping Pilot's last approach.
    val power get() = if (passage == Passage.Leave) 1f - fraction.ramp(0f, .77f) * .84f else fraction
    // Once a clip is fully open it stops invalidating its draw node, even though
    // later parts of the assembly still follow the same frame clock.
    val cover by derivedStateOf(structuralEqualityPolicy()) {
        when (passage) {
            Passage.Board -> fraction.ease(0f, .27f)
            Passage.Leave -> fraction.ease(.50f, 1f)
            Passage.Material, Passage.Tab -> fraction.ease(0f, 1f)
            Passage.Fade -> fraction
        }
    }

    val bezel by derivedStateOf(structuralEqualityPolicy()) { power.ease(.19f, if (kind == Visor) .33f else .445f) }
    val shields by derivedStateOf(structuralEqualityPolicy()) { power.ease(.415f, .635f) }
    val scan by derivedStateOf(structuralEqualityPolicy()) { power.ease(.48f, .695f) }
    val light get() = power.ramp(.20f, .96f)

    fun keyPosition(index: Int, count: Int): Float {
        val rank = when (kind) {
            Armour, Jaws, Seed, Filigree -> {
                val offset = index * 2 + 1 - count
                if (offset > 0) offset - 1 else -offset
            }
            Crystal, Nacelle, Binnacle -> count - 1 - index
            else -> index
        }
        return (rank + .5f) / count
    }

    fun key(position: Float): Float {
        val start = .705f + .19f * position
        return power.ease(start, start + .085f)
    }

    suspend fun play() {
        val start = withFrameNanos { it }
        while (fraction < 1f) {
            withFrameNanos { now ->
                fraction = ((now - start) / (duration * 1_000_000f)).coerceIn(0f, 1f)
            }
        }
    }
}

internal val LocalAssembly = staticCompositionLocalOf<DeckMotion?> { null }
