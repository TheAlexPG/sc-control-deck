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
import sc.game.telemetry.v1.Api.TelemetryStreamResponse
import sc.game.telemetry.v1.Api.TriggerGameActionStatus
import sc.game.telemetry.v1.Types

class TelemetryTest {
    private fun vehicle(edit: Types.VehicleState.Builder.() -> Unit): TelemetryStreamResponse = TelemetryStreamResponse.newBuilder()
        .setVehicle(Types.VehicleFrame.newBuilder().setState(Types.VehicleState.newBuilder().setClassName("DRAK_Cutlass_Black").apply(edit)))
        .build()

    private fun contract(revision: Int, title: String?): TelemetryStreamResponse {
        val tracked = Types.ActorContract.newBuilder().setRevision(revision)
        if (title != null) tracked.setDetails(Types.ContractDetails.newBuilder().setTitle(title))
        return TelemetryStreamResponse.newBuilder()
            .setActor(Types.ActorFrame.newBuilder().setState(Types.ActorState.newBuilder().setTrackedContract(tracked)))
            .build()
    }

    @Test fun missingValuesStayMissing() {
        val ship = FrameMapper().map(vehicle {}).ship!!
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
            vehicle {
                setHealth(0f)
                setShields(Types.VehicleShields.newBuilder().addFaces(0f).addFaces(1.4f))
            },
        ).ship!!
        assertEquals(0f, ship.hull!!, 0f)
        assertEquals(listOf(0f, 1f), ship.shieldFaces)
    }

    /** Recorded in 5.0.205.33738: in open space the game reports 3.4028235e38 metres above ground. */
    @Test fun thereIsNoGroundInOpenSpace() {
        fun above(metres: Float) = FrameMapper().map(
            vehicle { setFlight(Types.VehicleFlight.newBuilder().setInstruments(Types.VehicleFlightInstruments.newBuilder().setRadarAltitude(metres))) },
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

    private fun sitting(seat: String, role: Types.ActorCrewRole): TelemetryStreamResponse = TelemetryStreamResponse.newBuilder().setActor(
        Types.ActorFrame.newBuilder().setState(Types.ActorState.newBuilder().setSeatName(seat).setCrewRole(role)),
    ).build()

    /** Recorded in 5.0.205.33738: driving a Cyclone, the game sent no vehicle part at all. */
    @Test fun aVehicleWithoutDataIsKnownByItsSeat() {
        val ship = FrameMapper().map(sitting("TMBL_Cyclone_SCItem_Seat_Driver_1234567890", Types.ActorCrewRole.ACTOR_CREW_ROLE_PILOT)).ship!!
        assertEquals("Tumbril Cyclone", ship.name)
        assertEquals(false, ship.reported)
        assertEquals("greycat", StyleMatch.idFor(ship.className, ship.manufacturer))
        assertTrue(FrameMapper().map(vehicle {}).ship!!.reported)
    }

    @Test fun otherSeatsAreNotVehicles() {
        assertNull(FrameMapper().map(sitting("TMBL_Cyclone_SCItem_Seat_Driver_1", Types.ActorCrewRole.ACTOR_CREW_ROLE_UNSPECIFIED)).ship)
        assertNull(FrameMapper().map(sitting("Bar_Stool_SCItem_Seat_2", Types.ActorCrewRole.ACTOR_CREW_ROLE_CREW)).ship)
        assertNull(FrameMapper().map(sitting("", Types.ActorCrewRole.ACTOR_CREW_ROLE_PILOT)).ship)
    }

    @Test fun theStarIsNotListedTwice() {
        val location = Types.ActorLocation.newBuilder()
        for (name in listOf("Stanton System", "Stanton", "microTech", "New Babbage")) location.addHierarchy(Types.LocationName.newBuilder().setDisplayName(name))
        val frame = TelemetryStreamResponse.newBuilder()
            .setActor(Types.ActorFrame.newBuilder().setState(Types.ActorState.newBuilder().setLocation(location))).build()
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
