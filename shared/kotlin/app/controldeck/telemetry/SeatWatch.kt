package app.controldeck.telemetry

import app.controldeck.model.DeckState
import app.controldeck.model.LinkPhase

/**
 * Says when the pilot has boarded a ship or left it, so the deck can open the fitting screen.
 * It speaks only on a change, and leaving must last a moment: one frame without a ship is not a walk.
 */
class SeatWatch {
    enum class Change { Boarded, Left }

    private var aboard: Boolean? = null
    private var missingSince: Long? = null

    fun next(state: DeckState, now: Long): Change? {
        // Demo, menus, loading and a lost link say nothing about where the pilot is.
        if (state.link != LinkPhase.Live || state.pilot == null && state.ship == null) {
            missingSince = null
            return null
        }
        if (state.ship != null) {
            missingSince = null
            return if (aboard == true) null else Change.Boarded.also { aboard = true }
        }
        if (aboard == false) return null
        val since = missingSince ?: now.also { missingSince = it }
        if (aboard == true && now - since < LEAVE_MILLIS) return null
        aboard = false
        missingSince = null
        return Change.Left
    }

    private companion object {
        const val LEAVE_MILLIS = 1_000L
    }
}
