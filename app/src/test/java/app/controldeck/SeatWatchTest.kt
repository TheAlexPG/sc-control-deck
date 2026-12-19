package app.controldeck

import app.controldeck.model.DeckState
import app.controldeck.model.LinkPhase
import app.controldeck.telemetry.DemoFlight
import app.controldeck.telemetry.SeatWatch
import app.controldeck.telemetry.SeatWatch.Change
import app.controldeck.text.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeatWatchTest {
    private val flying = DemoFlight.at(20f, "rsi", EnglishStrings).copy(link = LinkPhase.Live)
    private val walking = flying.copy(ship = null, weapons = null)
    private val menu = DeckState(LinkPhase.Live)

    @Test fun speaksOnlyWhenThePilotMoves() {
        val w = SeatWatch()
        assertEquals(Change.Left, w.next(walking, 0))
        assertNull(w.next(walking, 50))
        assertEquals(Change.Boarded, w.next(flying, 100))
        assertNull(w.next(flying, 150))
    }

    @Test fun aDroppedFrameIsNotAWalk() {
        val w = SeatWatch()
        w.next(flying, 0)
        assertNull(w.next(walking, 100))
        assertNull(w.next(flying, 150))
        assertNull(w.next(walking, 200))
        assertNull(w.next(walking, 900))
        assertEquals(Change.Left, w.next(walking, 1_250))
    }

    @Test fun menusDemoAndLostLinkChangeNothing() {
        val w = SeatWatch()
        w.next(flying, 0)
        assertNull(w.next(menu, 5_000))
        assertNull(w.next(DeckState(LinkPhase.GameNotReachable), 9_000))
        assertNull(w.next(walking.copy(link = LinkPhase.Demo), 12_000))
        assertNull(w.next(flying, 15_000))
    }
}
