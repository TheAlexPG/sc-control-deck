package app.controldeck

import app.controldeck.model.DeckState
import app.controldeck.model.LinkPhase
import app.controldeck.telemetry.GameLink
import app.controldeck.telemetry.GrpcGame
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Runs against tools/mock-game. Set MOCK_PORT to the port it prints; without it these are skipped. */
class MockGameTest {
    private val port = System.getenv("MOCK_PORT")?.toIntOrNull()
    private val good = "test-passphrase"

    private fun link(): GameLink {
        assumeTrue("MOCK_PORT is not set", port != null)
        return GameLink(GrpcGame(port = port!!))
    }

    private fun <T> within(block: suspend () -> T): T = runBlocking { withTimeout(10_000) { block() } }

    @Test fun streamsTheShip() {
        val states = within { link().stream(good).first { it.ship != null } }
        assertTrue(states.inGame)
        assertTrue(states.ship!!.manufacturer in listOf("Drake Interplanetary", "Origin Jumpworks"))
        assertEquals(0.83f, states.ship!!.hull!!, 0.001f)
    }

    /** The mock pilot stands still at first. If equal states were dropped, nobody would notice time passing. */
    @Test fun identicalFramesStillArrive() {
        val states = within { link().stream(good).filter { it.link == LinkPhase.Live }.take(20).toList() }
        assertEquals(1, states.distinct().size)
    }

    @Test fun wrongPassphraseStopsInsteadOfGuessingAgain() {
        val seen = mutableListOf<DeckState>()
        within { link().stream("nope").toList(seen) }
        assertEquals(LinkPhase.WrongPassphrase, seen.last().link)
    }

    @Test fun listsAndTriggersActions() {
        val link = link()
        val ids = within { link.actions(good) }.map { it.id }
        assertTrue("v_some_future_action" in ids)
        assertTrue(within { link.trigger(good, "v_lights", null) }.ok)
        assertFalse(within { link.trigger("nope", "v_lights", null) }.ok)
    }

    @Test fun saysSoWhenTheGameIsNotRunning() {
        val state = within { GameLink(GrpcGame(port = 1)).stream(good).first { it.link != LinkPhase.Connecting } }
        assertEquals(LinkPhase.GameNotReachable, state.link)
    }
}
