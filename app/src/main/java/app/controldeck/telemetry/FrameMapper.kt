package app.controldeck.telemetry

import app.controldeck.model.*
import sc.game.telemetry.v1.Api.TelemetryStreamResponse
import sc.game.telemetry.v1.Types
import sc.game.telemetry.v1.Types.VehicleAnnunciator.AnnunciatorState

/**
 * Turns wire frames into [DeckState]. Give it every frame in order: the game sends the details of
 * the tracked contract once per revision, so a skipped frame could lose them.
 */
class FrameMapper {
    private var contractRevision: Int? = null
    private var contract: Contract? = null

    private val route = RouteTracker()

    fun map(frame: TelemetryStreamResponse): DeckState {
        val pilot = if (frame.hasActor()) pilot(frame.actor) else null
        val ship = if (frame.hasVehicle() && frame.vehicle.hasState()) ship(frame.vehicle.state) else seated(frame)
        val quantum = route.track(ship?.quantum, pilot?.location?.lastOrNull(), frame.header.gameTimeUnixMs)
        return DeckState(
            link = LinkPhase.Live,
            inGame = frame.game.state == Types.GameState.GAME_STATE_IN_GAME,
            ship = ship?.copy(quantum = quantum),
            pilot = pilot,
            weapons = if (frame.hasWeapons()) weapons(frame.weapons) else null,
        )
    }

    /** Crew of a vehicle whose data the game does not send. Passengers and bar chairs have no crew role. */
    private fun seated(frame: TelemetryStreamResponse): Ship? {
        if (!frame.hasActor() || frame.actor.state.crewRole == Types.ActorCrewRole.ACTOR_CREW_ROLE_UNSPECIFIED) return null
        return SeatName.vehicle(frame.actor.state.seatName)
    }

    private fun ship(v: Types.VehicleState): Ship {
        val flight = if (v.hasFlight()) v.flight else null
        val state = flight?.state
        val i = flight?.instruments
        return Ship(
            name = v.name.ifBlank { v.className },
            className = v.className,
            manufacturer = v.manufacturer,
            kind = when (v.type) {
                Types.VehicleType.VEHICLE_TYPE_SPACESHIP -> ShipKind.Spaceship
                Types.VehicleType.VEHICLE_TYPE_GROUND -> ShipKind.Ground
                Types.VehicleType.VEHICLE_TYPE_GRAVLEV -> ShipKind.Gravlev
                Types.VehicleType.VEHICLE_TYPE_BOAT -> ShipKind.Boat
                else -> ShipKind.Unknown
            },
            lights = v.lightsEnabled,
            doorsOpen = if (!v.hasDoors()) null else when (v.doors.openState) {
                Types.VehicleDoorState.DoorOpenState.DOOR_OPEN_STATE_OPENED -> true
                Types.VehicleDoorState.DoorOpenState.DOOR_OPEN_STATE_CLOSED -> false
                else -> null
            },
            doorsLocked = if (!v.hasDoors()) null else when (v.doors.lockState) {
                Types.VehicleDoorState.DoorLockState.DOOR_LOCK_STATE_LOCKED -> true
                Types.VehicleDoorState.DoorLockState.DOOR_LOCK_STATE_UNLOCKED -> false
                else -> null
            },
            shieldLevel = if (v.hasShields()) v.shields.level else null,
            shieldFaces = if (v.hasShields()) v.shields.facesList.map { it.coerceIn(0f, 1f) } else emptyList(),
            hull = if (v.hasHealth()) v.health.coerceIn(0f, 1f) else null,
            mode = if (!v.hasMasterMode()) null else when (v.masterMode.mode) {
                Types.VehicleMasterMode.VEHICLE_MASTER_MODE_NAVIGATION -> MasterMode.Nav
                Types.VehicleMasterMode.VEHICLE_MASTER_MODE_SCM -> MasterMode.Scm
                Types.VehicleMasterMode.VEHICLE_MASTER_MODE_STEALTH -> MasterMode.Stealth
                else -> MasterMode.Unknown
            },
            modeReady = !v.hasMasterMode() || v.masterMode.spooled,
            lamps = if (v.hasAnnunciators()) lamps(v.annunciators) else emptyList(),
            power = if (v.hasPower()) power(v.power) else emptyList(),
            assists = if (flight != null && flight.hasSettings()) assists(flight.settings) else emptyList(),
            landed = state?.isLanded ?: false,
            gear = if (state != null && state.hasGear()) deploy(state.gear) else null,
            vtol = if (state != null && state.hasVtol()) deploy(state.vtol) else null,
            speed = i?.speed ?: 0f,
            hydrogen = i?.hydrogenFuel ?: 0f,
            quantumFuel = if (i != null && i.hasQuantumFuel()) i.quantumFuel else null,
            g = if (i != null && i.hasGMeter()) i.gMeter.current else null,
            gPeak = if (i != null && i.hasGMeter()) i.gMeter.max else null,
            boostEngaged = i?.boost?.engaged ?: false,
            boostReserve = if (i != null && i.hasBoost()) i.boost.reserves else null,
            boostCritical = i?.boost?.critical ?: false,
            altitude = if (i != null && i.hasAltitude()) i.altitude else null,
            // With nothing below the ship the game sends the largest float there is, not an empty field.
            radarAltitude = i?.radarAltitude?.takeIf { it.isFinite() && it < 1e9f },
            verticalSpeed = i?.verticalSpeedIndicator ?: 0f,
            atmosphere = i?.atmosphericDensity ?: 0f,
            heading = i?.heading ?: 0f,
            quantum = if (v.hasQuantumTravel()) quantum(v.quantumTravel) else null,
        )
    }

    private fun quantum(q: Types.VehicleQuantumTravel) = Quantum(
        phase = when (q.state) {
            Types.QuantumTravelState.QUANTUM_TRAVEL_STATE_OFF -> QuantumPhase.Off
            Types.QuantumTravelState.QUANTUM_TRAVEL_STATE_IDLE -> QuantumPhase.Idle
            Types.QuantumTravelState.QUANTUM_TRAVEL_STATE_ALIGNING -> QuantumPhase.Aligning
            Types.QuantumTravelState.QUANTUM_TRAVEL_STATE_TRAVELING -> QuantumPhase.Traveling
            Types.QuantumTravelState.QUANTUM_TRAVEL_STATE_COOLDOWN -> QuantumPhase.Cooldown
            else -> QuantumPhase.Unknown
        },
        spool = q.spoolRatio,
        calibration = q.calibrationRatio,
        destination = if (q.hasDestination()) q.destination.displayName else null,
        etaSeconds = if (q.hasEtaSeconds()) q.etaSeconds else null,
        distanceMeters = if (q.hasRemainingDistanceM()) q.remainingDistanceM else null,
    )

    private fun deploy(s: Types.VehicleComponentDeploymentState) = when (s) {
        Types.VehicleComponentDeploymentState.VEHICLE_COMPONENT_DEPLOYMENT_STATE_RETRACTED -> Deploy.Retracted
        Types.VehicleComponentDeploymentState.VEHICLE_COMPONENT_DEPLOYMENT_STATE_DEPLOYING -> Deploy.Deploying
        Types.VehicleComponentDeploymentState.VEHICLE_COMPONENT_DEPLOYMENT_STATE_DEPLOYED -> Deploy.Deployed
        Types.VehicleComponentDeploymentState.VEHICLE_COMPONENT_DEPLOYMENT_STATE_RETRACTING -> Deploy.Retracting
        else -> Deploy.Unknown
    }

    private fun lamps(a: Types.VehicleAnnunciator) = listOf(
        lamp(LampId.Power, a.pwr), lamp(LampId.Weapons, a.wpn),
        lamp(LampId.Thrusters, a.thr), lamp(LampId.Shields, a.shld),
        lamp(LampId.Cooling, a.cool), lamp(LampId.QuantumDrive, a.qdrv),
        lamp(LampId.Radar, a.radr), lamp(LampId.Proximity, a.prox),
        lamp(LampId.Hit, a.hit), lamp(LampId.Missile, a.misl),
    )

    private fun lamp(id: LampId, s: AnnunciatorState) = when (s) {
        AnnunciatorState.ANNUNCIATOR_STATE_NOMINAL -> Lamp(id, LampLevel.Nominal)
        AnnunciatorState.ANNUNCIATOR_STATE_OFF -> Lamp(id, LampLevel.Off)
        AnnunciatorState.ANNUNCIATOR_STATE_MINOR_FLASHING -> Lamp(id, LampLevel.Minor, flashing = true)
        AnnunciatorState.ANNUNCIATOR_STATE_MINOR_ON -> Lamp(id, LampLevel.Minor)
        AnnunciatorState.ANNUNCIATOR_STATE_MAJOR_FLASHING -> Lamp(id, LampLevel.Major, flashing = true)
        AnnunciatorState.ANNUNCIATOR_STATE_MAJOR_ON -> Lamp(id, LampLevel.Major)
        else -> Lamp(id, LampLevel.Unknown)
    }

    private fun power(p: Types.VehiclePowerState) = listOf(
        Toggle(SystemId.PowerPlant, true, p.powerplants), Toggle(SystemId.Engines, true, p.engines),
        Toggle(SystemId.Weapons, true, p.weapons), Toggle(SystemId.ShieldGenerators, true, p.shieldGenerators),
        Toggle(SystemId.Coolers, true, p.coolers), Toggle(SystemId.Sensors, true, p.sensors),
        Toggle(SystemId.LifeSupport, true, p.lifeSupport), Toggle(SystemId.Gravity, true, p.gravityGenerators),
        Toggle(SystemId.ShieldEmitters, true, p.shieldEmitters),
    )

    private fun assists(s: Types.VehicleFlightSettings): List<Toggle> {
        fun t(id: SystemId, a: Types.Availability) = Toggle(id, a.enabled, a.active)
        return listOf(
            t(SystemId.Coupled, s.ifcsCoupled), t(SystemId.GSafe, s.ifcsGSafe),
            t(SystemId.Esp, s.ifcsEsp), t(SystemId.GravityCompensation, s.ifcsGravityCompensation),
            t(SystemId.WindCompensation, s.ifcsWindCompensation), t(SystemId.CruiseControl, s.ifcsCruiseMode),
            t(SystemId.SpeedLimiter, s.ifcsSpeedLimiter), t(SystemId.ProximityAssist, s.ifcsProximityAssist),
            t(SystemId.LandingAssist, s.ifcsProximityAssistLanding), t(SystemId.Stability, s.ifcsStability),
        )
    }

    private fun vital(g: Types.Gauge) = Vital(g.current, g.max)

    private fun pilot(a: Types.ActorFrame): Pilot {
        val v = a.vitals
        val s = a.state
        return Pilot(
            name = s.playerName,
            situation = situation(s),
            seat = s.seatName,
            credits = s.uecBalance,
            crimeStat = s.crimeStat,
            location = if (s.hasLocation()) places(s.location.hierarchyList.map { it.displayName }) else emptyList(),
            jurisdiction = if (s.hasLocation() && s.location.hasJurisdiction()) s.location.jurisdiction.displayName else null,
            armistice = s.hasLocation() && s.location.armisticeZone,
            health = vital(v.health), oxygen = vital(v.oxygen), hunger = vital(v.hunger),
            thirst = vital(v.thirst), bodyTemperature = vital(v.bodyTemperature),
            heartRate = v.heartRate, gravity = v.gravity, pressure = v.pressure,
            outsideTemperature = a.environment.externalTemperature,
            radiation = a.environment.ambientRadiationRate,
            breathable = a.environment.breathableAtmosphere,
            contract = contract(s),
        )
    }

    /** The game lists the system and then its star under the same name ("Stanton System", "Stanton"). */
    private fun places(names: List<String>): List<String> = names.filter { it.isNotBlank() }
        .fold(emptyList()) { kept, name -> if (kept.lastOrNull()?.startsWith(name) == true) kept else kept + name }

    private fun contract(s: Types.ActorState): Contract? {
        if (!s.hasTrackedContract()) {
            contractRevision = null
            contract = null
            return null
        }
        val tracked = s.trackedContract
        if (tracked.hasDetails()) {
            val d = tracked.details
            contract = Contract(
                title = d.title,
                giver = d.giverName,
                objective = if (d.hasCurrentObjective()) d.currentObjective.text else null,
                done = d.objectivesCompleted,
                total = d.objectivesTotal,
                endsAtMillis = if (d.hasEndsAtUnixMs()) d.endsAtUnixMs else null,
            )
        } else if (contractRevision != null && contractRevision != tracked.revision) {
            // A newer revision whose details have not arrived yet: the old ones are wrong now.
            contract = null
        }
        contractRevision = tracked.revision
        return contract
    }

    private fun situation(s: Types.ActorState): Situation = when (s.locomotion) {
        Types.ActorLocomotionState.ACTOR_LOCOMOTION_STATE_ON_FOOT -> Situation.OnFoot
        Types.ActorLocomotionState.ACTOR_LOCOMOTION_STATE_EVA -> Situation.Eva
        Types.ActorLocomotionState.ACTOR_LOCOMOTION_STATE_SEATED -> when (s.crewRole) {
            Types.ActorCrewRole.ACTOR_CREW_ROLE_PILOT -> Situation.Piloting
            Types.ActorCrewRole.ACTOR_CREW_ROLE_GUNNER -> Situation.Turret
            Types.ActorCrewRole.ACTOR_CREW_ROLE_CREW -> Situation.CrewSeat
            else -> Situation.Seated
        }
        else -> Situation.Unknown
    }

    private fun weapons(w: Types.WeaponsFrame): Weapons {
        fun pods(type: Types.Countermeasures.CountermeasureType) =
            w.countermeasuresList.filter { it.type == type }.takeIf { it.isNotEmpty() }?.sumOf { it.amount }
        return Weapons(
            group = w.presetName,
            list = w.weaponsList.map { Weapon(it.name, it.isPowered, it.readyToFire, it.containedInPreset) },
            decoys = pods(Types.Countermeasures.CountermeasureType.COUNTERMEASURE_TYPE_DECOY),
            noise = pods(Types.Countermeasures.CountermeasureType.COUNTERMEASURE_TYPE_NOISE),
            gimbalsLocked = w.settings.gimbalsLocked,
            staggered = w.settings.staggeredFire,
        )
    }
}
