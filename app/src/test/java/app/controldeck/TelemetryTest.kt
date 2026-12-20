package app.controldeck

import app.controldeck.style.StyleMatch
import app.controldeck.telemetry.FrameMapper
import app.controldeck.telemetry.GameLink
import app.controldeck.text.EnglishStrings
import app.controldeck.ui.ActionNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sc.game.telemetry.v1.*

class TelemetryTest {
    private fun vehicle(state: VehicleState = VehicleState()) =
        TelemetryStreamResponse(vehicle = VehicleFrame(state = state.copy(class_name = "DRAK_Cutlass_Black")))

    private fun actor(state: ActorState) = TelemetryStreamResponse(actor = ActorFrame(state = state))

    private fun contract(revision: Int, title: String?) =
        actor(ActorState(tracked_contract = ActorContract(revision = revision, details = title?.let { ContractDetails(title = it) })))

    @Test fun missingValuesStayMissing() {
        val ship = FrameMapper().map(vehicle()).ship!!
        assertEquals("DRAK_Cutlass_Black", ship.name)
        assertNull(ship.hull)
        assertNull(ship.shieldLevel)
        assertNull(ship.quantumFuel)
        assertNull(ship.quantum)
        assertNull(ship.gear)
        assertNull(ship.mode)
        assertNull(ship.boostReserve)
        assertTrue(ship.lamps.isEmpty())
    }

    @Test fun realZeroIsNotMissing() {
        val ship = FrameMapper().map(
            vehicle(VehicleState(health = 0f, shields = VehicleShields(faces = listOf(0f, 1.4f)))),
        ).ship!!
        assertEquals(0f, ship.hull!!, 0f)
        assertEquals(listOf(0f, 1f), ship.shieldFaces)
    }

    /** Recorded in 5.0.205.33738: in open space the game reports 3.4028235e38 metres above ground. */
    @Test fun thereIsNoGroundInOpenSpace() {
        fun above(metres: Float) = FrameMapper().map(
            vehicle(VehicleState(flight = VehicleFlight(instruments = VehicleFlightInstruments(radar_altitude = metres)))),
        ).ship!!.radarAltitude
        assertNull(above(Float.MAX_VALUE))
        assertEquals(4.5f, above(4.5f)!!, 0f)
        assertEquals(0f, above(0f)!!, 0f)
    }

    @Test fun onFootThereIsNoShip() = assertNull(FrameMapper().map(contract(1, "A")).ship)

    @Test fun contractDetailsAreKeptUntilTheyChange() {
        val m = FrameMapper()
        assertEquals("A", m.map(contract(1, "A")).pilot!!.contract!!.title)
        assertEquals("A", m.map(contract(1, null)).pilot!!.contract!!.title)
        assertNull(m.map(contract(2, null)).pilot!!.contract)
        assertNull(m.map(contract(2, null)).pilot!!.contract)
        assertEquals("B", m.map(contract(2, "B")).pilot!!.contract!!.title)
    }

    private fun sitting(seat: String, role: ActorCrewRole) = actor(ActorState(seat_name = seat, crew_role = role))

    /** Recorded in 5.0.205.33738: driving a Cyclone, the game sent no vehicle part at all. */
    @Test fun aVehicleWithoutDataIsKnownByItsSeat() {
        val ship = FrameMapper().map(sitting("TMBL_Cyclone_SCItem_Seat_Driver_1234567890", ActorCrewRole.ACTOR_CREW_ROLE_PILOT)).ship!!
        assertEquals("Tumbril Cyclone", ship.name)
        assertEquals(false, ship.reported)
        assertEquals("greycat", StyleMatch.idFor(ship.className, ship.manufacturer))
        assertTrue(FrameMapper().map(vehicle()).ship!!.reported)
    }

    @Test fun otherSeatsAreNotVehicles() {
        assertNull(FrameMapper().map(sitting("TMBL_Cyclone_SCItem_Seat_Driver_1", ActorCrewRole.ACTOR_CREW_ROLE_UNSPECIFIED)).ship)
        assertNull(FrameMapper().map(sitting("Bar_Stool_SCItem_Seat_2", ActorCrewRole.ACTOR_CREW_ROLE_CREW)).ship)
        assertNull(FrameMapper().map(sitting("", ActorCrewRole.ACTOR_CREW_ROLE_PILOT)).ship)
    }

    @Test fun theStarIsNotListedTwice() {
        val places = listOf("Stanton System", "Stanton", "microTech", "New Babbage").map { LocationName(display_name = it) }
        val frame = actor(ActorState(location = ActorLocation(hierarchy = places)))
        assertEquals(listOf("Stanton System", "microTech", "New Babbage"), FrameMapper().map(frame).pilot!!.location)
    }

    @Test fun onlyOkCountsAsDone() = TriggerGameActionStatus.entries.forEach {
        assertEquals(it == TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_OK, GameLink.describe(it).ok)
    }

    @Test fun dangerousActionsAreGuardedAndNeverPinnedByDefault() {
        val ids = listOf("v_eject", "v_self_destruct", "v_lights", "v_toggle_landing_system")
        assertTrue(ActionNames.needsConfirmation("v_eject"))
        assertTrue(ActionNames.needsConfirmation("v_self_destruct"))
        assertEquals(setOf("v_lights", "v_toggle_landing_system"), ActionNames.defaultPins(ids).toSet())
        assertEquals("Some new thing", ActionNames.label("v_some_new_thing", EnglishStrings))
    }
}
