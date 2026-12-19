package app.controldeck

import app.controldeck.model.*
import app.controldeck.telemetry.DemoFlight
import app.controldeck.telemetry.RouteTracker
import app.controldeck.telemetry.ThreatTracker
import app.controldeck.text.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackersTest {
    private fun jump(left: Double?) = Quantum(QuantumPhase.Traveling, 1f, 1f, "Crusader", 60f, left)
    private val idle = Quantum(QuantumPhase.Idle, 0f, 0f)

    @Test fun progressIsMeasuredFromTheStartOfTheJump() {
        val r = RouteTracker()
        r.track(idle, "Hurston")
        assertEquals(0f, r.track(jump(1000.0), "Stanton")!!.progress!!, 0.001f)
        val half = r.track(jump(500.0), "Stanton")!!
        assertEquals(0.5f, half.progress!!, 0.001f)
        assertEquals("Hurston", half.origin)
        assertNull(r.track(jump(null), "Stanton")!!.progress)
    }

    @Test fun joiningHalfwayDoesNotInventProgress() {
        val q = RouteTracker().track(jump(500.0), "Stanton")!!
        assertNull(q.progress)
        assertNull(q.origin)
    }

    /** Recorded on the way to Nyx I in 5.0.205.33738, where the game kept saying 238 m/s. */
    @Test fun theJumpSpeedComesFromTheShrinkingDistance() {
        val r = RouteTracker()
        r.track(idle, "Stanton Gateway", 0)
        assertNull(r.track(jump(14094494596.0), null, 105_500)!!.metersPerSecond)
        val speed = r.track(jump(13742239256.0), null, 106_534)!!.metersPerSecond!!
        assertEquals(340_672.0, speed / 1000, 100.0)
        assertNull(r.track(idle, "Nyx I", 190_000)!!.metersPerSecond)
    }

    @Test fun eachJumpStartsFromZero() {
        val r = RouteTracker()
        r.track(idle, "Hurston"); r.track(jump(1000.0), null); r.track(jump(10.0), null)
        r.track(idle, "Crusader")
        val second = r.track(jump(300.0), null)!!
        assertEquals(0f, second.progress!!, 0.001f)
        assertEquals("Crusader", second.origin)
    }

    private fun ship(faces: List<Float> = listOf(1f, 1f, 1f, 1f), hull: Float = 1f, id: String = "A", landed: Boolean = false, vararg lit: Pair<LampId, LampLevel>) =
        Ship("Ship", id, "Maker", shieldFaces = faces, hull = hull, landed = landed, lamps = lit.map { Lamp(it.first, it.second) })

    @Test fun aHitIsHeldAndNamesTheSideThatLostShield() {
        val t = ThreatTracker()
        t.next(ship(), 0)
        val hit = t.next(ship(listOf(1f, 1f, 0.8f, 0.99f), lit = arrayOf(LampId.Hit to LampLevel.Major)), 50)
        assertEquals(listOf(Threat(ThreatKind.Hit, 2)), hit)
        assertEquals(listOf(Threat(ThreatKind.Hit, 2)), t.next(ship(listOf(1f, 1f, 0.8f, 0.99f)), 1000))
        assertTrue(t.next(ship(listOf(1f, 1f, 0.8f, 0.99f)), 1400).isEmpty())
    }

    @Test fun aHitWithoutShieldLossHasNoSide() {
        val t = ThreatTracker()
        t.next(ship(), 0)
        assertEquals(listOf(Threat(ThreatKind.Hit, null)), t.next(ship(lit = arrayOf(LampId.Hit to LampLevel.Minor)), 50))
    }

    @Test fun missileComesBeforeEverythingElse() {
        val t = ThreatTracker()
        t.next(ship(hull = 0.3f), 0)
        val all = t.next(ship(listOf(0f, 1f, 1f, 1f), 0.2f, lit = arrayOf(LampId.Hit to LampLevel.Major, LampId.Missile to LampLevel.Major)), 50)
        assertEquals(listOf(ThreatKind.Missile, ThreatKind.HullCritical, ThreatKind.Hit, ThreatKind.ShieldDown), all.map { it.kind })
        assertEquals(0, all.last().face)
    }

    /** Recorded in 5.0.205.33738: a Golem touching down at 6 m/s with its gear out had a major proximity lamp. */
    @Test fun aGentleLandingIsNotACollision() {
        val close = ship(lit = arrayOf(LampId.Proximity to LampLevel.Major))
        assertTrue(ThreatTracker().next(close.copy(gear = Deploy.Deployed, speed = 6f), 0).isEmpty())
        for (dangerous in listOf(close.copy(gear = Deploy.Deployed, speed = 60f), close.copy(gear = Deploy.Retracted, speed = 6f), close)) {
            assertEquals(listOf(ThreatKind.Collision), ThreatTracker().next(dangerous, 0).map { it.kind })
        }
    }

    /** Recorded in 5.0.205.33738: a Liberator in NAV mode reports its shield lamp off and all four faces at 0. */
    @Test fun switchingShieldsOffForNavIsNotALostShield() {
        val t = ThreatTracker()
        t.next(ship(), 0)
        val nav = ship(listOf(0f, 0f, 0f, 0f), lit = arrayOf(LampId.Shields to LampLevel.Off))
        assertTrue(nav.shieldsOff)
        assertTrue(t.next(nav, 50).isEmpty())
        assertEquals(listOf(ThreatKind.ShieldDown), ThreatTracker().apply { next(ship(), 0) }.next(ship(listOf(0f, 1f, 1f, 1f)), 50).map { it.kind })
    }

    @Test fun changingShipOrLandingRaisesNoFalseAlarm() {
        val t = ThreatTracker()
        t.next(ship(), 0)
        assertTrue(t.next(ship(listOf(0f, 0f), 0.1f, id = "B"), 50).isEmpty())
        assertTrue(t.next(ship(listOf(0f, 0f), 0.1f, id = "B", landed = true, lit = arrayOf(LampId.Proximity to LampLevel.Major)), 100).isEmpty())
        assertTrue(t.next(null, 150).isEmpty())
    }

    @Test fun theDemoShowsEveryKindOfThreatThatMattersInAFight() {
        val t = ThreatTracker()
        val seen = (0 until 1200).flatMap { i -> t.next(DemoFlight.at(i / 20f, "rsi", EnglishStrings).ship, i * 50L) }.map { it.kind }.toSet()
        assertTrue("saw $seen", seen.containsAll(listOf(ThreatKind.Missile, ThreatKind.Hit, ThreatKind.ShieldDown)))
    }

    @Test fun systemTilesPressOnlyWhatTheGameOffers() {
        val offered = listOf(DeckAction("v_power_toggle_shields", "spaceship_power", false))
        assertEquals("v_power_toggle_shields", SystemActions.toggleFor(SystemId.ShieldGenerators, offered)?.id)
        assertNull(SystemActions.toggleFor(SystemId.Weapons, offered))
        assertNull(SystemActions.toggleFor(SystemId.Coolers, offered))
    }
}
