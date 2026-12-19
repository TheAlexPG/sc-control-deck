package app.controldeck.ui

import app.controldeck.model.LinkPhase
import app.controldeck.style.DeckStyles
import app.controldeck.style.SurfaceBatch
import app.controldeck.telemetry.DemoFlight
import app.controldeck.telemetry.SeatWatch
import app.controldeck.telemetry.SeatWatch.Change.*
import app.controldeck.text.EnglishStrings
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class BoardingTest {
    @Test fun everyMakerAssemblesAndPowersDownWithinBudget() {
        for (style in DeckStyles.all) {
            val nav = DeckNavigation(Screen.Pilot, style)
            nav.seat(Boarded, style)
            val clock = requireNotNull(nav.motion)
            assertTrue(clock.duration in 1400..2200)
            assertEquals(0f, clock.cover)
            clock.fraction = .35f
            assertEquals(1f, clock.cover)
            assertTrue(clock.bezel > 0f)
            assertEquals(0f, clock.shields)
            clock.fraction = .68f
            assertEquals(1f, clock.shields)
            assertTrue(clock.scan > .9f)
            for (count in 1..8) {
                val order = List(count) { clock.keyPosition(it, count) }
                assertEquals(List(count) { (it+.5f)/count }, order.sorted())
            }
            val keys = List(8) { clock.keyPosition(it, 8) }
            assertTrue(keys.all { clock.key(it) == 0f })
            clock.fraction = .84f
            assertTrue(keys.map { clock.key(it) }.distinct().size > 1)
            clock.fraction = 1f
            assertTrue(keys.all { clock.key(it) == 1f })
            nav.finish(clock)
            nav.seat(Left, style)
            val exit = requireNotNull(nav.motion)
            assertTrue(exit.duration in 600..900)
            assertEquals(1f, exit.scan)
            exit.fraction = 1f
            assertEquals(0f, exit.bezel)
            assertEquals(1f, exit.cover)
        }
    }

    @Test fun lateMakerResolutionKeepsTheOriginalPilotUntilCovered() {
        val nav = DeckNavigation(Screen.Pilot, DeckStyles.Rsi)
        val pilot = nav.current
        nav.seat(Boarded, DeckStyles.Rsi)
        nav.style(DeckStyles.Drake)
        val board = requireNotNull(nav.motion)
        assertSame(pilot, board.from)
        assertEquals(Passage.Board, board.passage)
        assertEquals(DeckStyles.Drake.hero, board.kind)
        board.fraction = .6f
        nav.tab(Screen.Actions)
        nav.finish(board)
        assertEquals(Screen.Actions, nav.current.screen)
        assertTrue(requireNotNull(nav.motion).duration < 220)
        nav.seat(Left, DeckStyles.Drake)
        assertEquals(Screen.Actions, nav.current.screen)
    }

    @Test fun showroomArmsExactlyOneFlightEvenAcrossOtherTabs() {
        val nav = DeckNavigation(Screen.Style, DeckStyles.Rsi)
        nav.style(DeckStyles.Banu, picked = true)
        assertEquals(Passage.Material, nav.motion?.passage)
        nav.tab(Screen.Systems)
        nav.tab(Screen.Flight)
        assertEquals(Passage.Board, nav.motion?.passage)
        nav.tab(Screen.Flight)
        assertNull(nav.motion)
        nav.tab(Screen.Pilot)
        nav.tab(Screen.Flight)
        assertEquals(Passage.Tab, nav.motion?.passage)
    }

    @Test fun noEffectsAlwaysUsesOnePlainFade() {
        val nav = DeckNavigation(Screen.Pilot, DeckStyles.Aegis)
        nav.effects = false
        nav.seat(Boarded, DeckStyles.Origin)
        assertEquals(Passage.Fade, nav.motion?.passage)
        assertEquals(200, nav.motion?.duration)
        nav.seat(Left, DeckStyles.Origin)
        assertEquals(Passage.Fade, nav.motion?.passage)
        nav.tab(Screen.Style)
        nav.style(DeckStyles.Mirai, picked = true)
        assertEquals(Passage.Fade, nav.motion?.passage)
        nav.tab(Screen.Flight)
        assertEquals(Passage.Fade, nav.motion?.passage)
    }

    @Test fun onlyAConfirmedDepartureRearmsTheSameShip() {
        val style = DeckStyles.Rsi
        val nav = DeckNavigation(Screen.Pilot, style)
        val watch = SeatWatch()
        val seated = DemoFlight.at(8f, style.id, EnglishStrings).copy(link = LinkPhase.Live)
        fun sample(aboard: Boolean, ms: Long) {
            watch.next(if (aboard) seated else seated.copy(ship = null), ms)?.let { nav.seat(it,style) }
        }
        sample(true,0)
        val original = nav.motion
        sample(false,100)
        sample(true,1099)
        assertSame(original, nav.motion)
        sample(false,2000)
        sample(false,3000)
        assertEquals(Passage.Leave, nav.motion?.passage)
        sample(true,3500)
        assertNotSame(original, nav.motion)
        assertEquals(Passage.Board, nav.motion?.passage)
    }

    @Test fun clockWaitsForPlacementAndAllPrints() = runTest {
        val batch = SurfaceBatch()
        val ready = async { kotlinx.coroutines.withTimeout(1_000) { batch.awaitReady() } }
        yield()
        assertFalse(ready.isCompleted)
        batch.started()
        batch.started()
        batch.placed.complete(Unit)
        batch.finished()
        yield()
        assertFalse(ready.isCompleted)
        batch.finished()
        ready.await()
    }
}
