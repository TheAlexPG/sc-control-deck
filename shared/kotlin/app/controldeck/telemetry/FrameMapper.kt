package app.controldeck.telemetry

import app.controldeck.model.*
import sc.game.telemetry.v1.*
import sc.game.telemetry.v1.VehicleAnnunciator.AnnunciatorState
import sc.game.telemetry.v1.Countermeasures.CountermeasureType

/**
 * Turns wire frames into [DeckState]. Give it every frame in order: the game sends the details of
 * the tracked contract once per revision, so a skipped frame could lose them.
 */
class FrameMapper {
    private var contractRevision: Int? = null
    private var contract: Contract? = null

    private val route = RouteTracker()

    fun map(frame: TelemetryStreamResponse): DeckState {
        val pilot = frame.actor?.let(::pilot)
        val ship = frame.vehicle?.state?.let(::ship) ?: seated(frame)
        val quantum = route.track(ship?.quantum, pilot?.location?.lastOrNull(), frame.header_?.game_time_unix_ms ?: 0L)
        return DeckState(
            link = LinkPhase.Live,
            inGame = frame.game?.state == GameState.GAME_STATE_IN_GAME,
            ship = ship?.copy(quantum = quantum),
            pilot = pilot,
            weapons = frame.weapons?.let(::weapons),
        )
    }

    /** Crew of a vehicle whose data the game does not send. Passengers and bar chairs have no crew role. */
    private fun seated(frame: TelemetryStreamResponse): Ship? {
        val actor = frame.actor?.state ?: return null
        if (actor.crew_role == ActorCrewRole.ACTOR_CREW_ROLE_UNSPECIFIED) return null
        return SeatName.vehicle(actor.seat_name)
    }

    private fun ship(v: VehicleState): Ship {
        val state = v.flight?.state
        val i = v.flight?.instruments
        return Ship(
            name = v.name.ifBlank { v.class_name },
            className = v.class_name,
            manufacturer = v.manufacturer,
            kind = when (v.type) {
                VehicleType.VEHICLE_TYPE_SPACESHIP -> ShipKind.Spaceship
                VehicleType.VEHICLE_TYPE_GROUND -> ShipKind.Ground
                VehicleType.VEHICLE_TYPE_GRAVLEV -> ShipKind.Gravlev
                VehicleType.VEHICLE_TYPE_BOAT -> ShipKind.Boat
                else -> ShipKind.Unknown
            },
            lights = v.lights_enabled,
            doorsOpen = when (v.doors?.open_state) {
                VehicleDoorState.DoorOpenState.DOOR_OPEN_STATE_OPENED -> true
                VehicleDoorState.DoorOpenState.DOOR_OPEN_STATE_CLOSED -> false
                else -> null
            },
            doorsLocked = when (v.doors?.lock_state) {
                VehicleDoorState.DoorLockState.DOOR_LOCK_STATE_LOCKED -> true
                VehicleDoorState.DoorLockState.DOOR_LOCK_STATE_UNLOCKED -> false
                else -> null
            },
            shieldLevel = v.shields?.level,
            shieldFaces = v.shields?.faces.orEmpty().map { it.coerceIn(0f, 1f) },
            hull = v.health?.coerceIn(0f, 1f),
            mode = v.master_mode?.let {
                when (it.mode) {
                    VehicleMasterMode.VEHICLE_MASTER_MODE_NAVIGATION -> MasterMode.Nav
                    VehicleMasterMode.VEHICLE_MASTER_MODE_SCM -> MasterMode.Scm
                    VehicleMasterMode.VEHICLE_MASTER_MODE_STEALTH -> MasterMode.Stealth
                    else -> MasterMode.Unknown
                }
            },
            modeReady = v.master_mode?.spooled ?: true,
            lamps = v.annunciators?.let(::lamps).orEmpty(),
            power = v.power?.let(::power).orEmpty(),
            assists = v.flight?.settings?.let(::assists).orEmpty(),
            landed = state?.is_landed ?: false,
            gear = state?.gear?.let(::deploy),
            vtol = state?.vtol?.let(::deploy),
            speed = i?.speed ?: 0f,
            hydrogen = i?.hydrogen_fuel ?: 0f,
            quantumFuel = i?.quantum_fuel,
            g = i?.g_meter?.current,
            gPeak = i?.g_meter?.max,
            boostEngaged = i?.boost?.engaged ?: false,
            boostReserve = i?.boost?.reserves,
            boostCritical = i?.boost?.critical ?: false,
            altitude = i?.altitude,
            // With nothing below the ship the game sends the largest float there is, not an empty field.
            radarAltitude = i?.radar_altitude?.takeIf { it.isFinite() && it < 1e9f },
            verticalSpeed = i?.vertical_speed_indicator ?: 0f,
            atmosphere = i?.atmospheric_density ?: 0f,
            heading = i?.heading ?: 0f,
            quantum = v.quantum_travel?.let(::quantum),
        )
    }

    private fun quantum(q: VehicleQuantumTravel) = Quantum(
        phase = when (q.state) {
            QuantumTravelState.QUANTUM_TRAVEL_STATE_OFF -> QuantumPhase.Off
            QuantumTravelState.QUANTUM_TRAVEL_STATE_IDLE -> QuantumPhase.Idle
            QuantumTravelState.QUANTUM_TRAVEL_STATE_ALIGNING -> QuantumPhase.Aligning
            QuantumTravelState.QUANTUM_TRAVEL_STATE_TRAVELING -> QuantumPhase.Traveling
            QuantumTravelState.QUANTUM_TRAVEL_STATE_COOLDOWN -> QuantumPhase.Cooldown
            else -> QuantumPhase.Unknown
        },
        spool = q.spool_ratio,
        calibration = q.calibration_ratio,
        destination = q.destination?.display_name,
        etaSeconds = q.eta_seconds,
        distanceMeters = q.remaining_distance_m,
    )

    private fun deploy(s: VehicleComponentDeploymentState) = when (s) {
        VehicleComponentDeploymentState.VEHICLE_COMPONENT_DEPLOYMENT_STATE_RETRACTED -> Deploy.Retracted
        VehicleComponentDeploymentState.VEHICLE_COMPONENT_DEPLOYMENT_STATE_DEPLOYING -> Deploy.Deploying
        VehicleComponentDeploymentState.VEHICLE_COMPONENT_DEPLOYMENT_STATE_DEPLOYED -> Deploy.Deployed
        VehicleComponentDeploymentState.VEHICLE_COMPONENT_DEPLOYMENT_STATE_RETRACTING -> Deploy.Retracting
        else -> Deploy.Unknown
    }

    private fun lamps(a: VehicleAnnunciator) = listOf(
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

    private fun power(p: VehiclePowerState) = listOf(
        Toggle(SystemId.PowerPlant, true, p.powerplants), Toggle(SystemId.Engines, true, p.engines),
        Toggle(SystemId.Weapons, true, p.weapons), Toggle(SystemId.ShieldGenerators, true, p.shield_generators),
        Toggle(SystemId.Coolers, true, p.coolers), Toggle(SystemId.Sensors, true, p.sensors),
        Toggle(SystemId.LifeSupport, true, p.life_support), Toggle(SystemId.Gravity, true, p.gravity_generators),
        Toggle(SystemId.ShieldEmitters, true, p.shield_emitters),
    )

    private fun assists(s: VehicleFlightSettings): List<Toggle> {
        fun t(id: SystemId, a: Availability?) = Toggle(id, a?.enabled ?: false, a?.active ?: false)
        return listOf(
            t(SystemId.Coupled, s.ifcs_coupled), t(SystemId.GSafe, s.ifcs_g_safe),
            t(SystemId.Esp, s.ifcs_esp), t(SystemId.GravityCompensation, s.ifcs_gravity_compensation),
            t(SystemId.WindCompensation, s.ifcs_wind_compensation), t(SystemId.CruiseControl, s.ifcs_cruise_mode),
            t(SystemId.SpeedLimiter, s.ifcs_speed_limiter), t(SystemId.ProximityAssist, s.ifcs_proximity_assist),
            t(SystemId.LandingAssist, s.ifcs_proximity_assist_landing), t(SystemId.Stability, s.ifcs_stability),
        )
    }

    private fun vital(g: Gauge?) = Vital(g?.current ?: 0f, g?.max ?: 0f)

    private fun pilot(a: ActorFrame): Pilot {
        val v = a.vitals ?: ActorVitals()
        val s = a.state ?: ActorState()
        val outside = a.environment ?: ActorEnvironment()
        return Pilot(
            name = s.player_name,
            situation = situation(s),
            seat = s.seat_name,
            credits = s.uec_balance,
            crimeStat = s.crime_stat,
            location = places(s.location?.hierarchy.orEmpty().map { it.display_name }),
            jurisdiction = s.location?.jurisdiction?.display_name,
            armistice = s.location?.armistice_zone ?: false,
            health = vital(v.health), oxygen = vital(v.oxygen), hunger = vital(v.hunger),
            thirst = vital(v.thirst), bodyTemperature = vital(v.body_temperature),
            heartRate = v.heart_rate, gravity = v.gravity, pressure = v.pressure,
            outsideTemperature = outside.external_temperature,
            radiation = outside.ambient_radiation_rate,
            breathable = outside.breathable_atmosphere,
            contract = contract(s),
        )
    }

    /** The game lists the system and then its star under the same name ("Stanton System", "Stanton"). */
    private fun places(names: List<String>): List<String> = names.filter { it.isNotBlank() }
        .fold(emptyList()) { kept, name -> if (kept.lastOrNull()?.startsWith(name) == true) kept else kept + name }

    private fun contract(s: ActorState): Contract? {
        val tracked = s.tracked_contract
        if (tracked == null) {
            contractRevision = null
            contract = null
            return null
        }
        val d = tracked.details
        if (d != null) {
            contract = Contract(
                title = d.title,
                giver = d.giver_name,
                objective = d.current_objective?.text,
                done = d.objectives_completed,
                total = d.objectives_total,
                endsAtMillis = d.ends_at_unix_ms,
            )
        } else if (contractRevision != null && contractRevision != tracked.revision) {
            // A newer revision whose details have not arrived yet: the old ones are wrong now.
            contract = null
        }
        contractRevision = tracked.revision
        return contract
    }

    private fun situation(s: ActorState): Situation = when (s.locomotion) {
        ActorLocomotionState.ACTOR_LOCOMOTION_STATE_ON_FOOT -> Situation.OnFoot
        ActorLocomotionState.ACTOR_LOCOMOTION_STATE_EVA -> Situation.Eva
        ActorLocomotionState.ACTOR_LOCOMOTION_STATE_SEATED -> when (s.crew_role) {
            ActorCrewRole.ACTOR_CREW_ROLE_PILOT -> Situation.Piloting
            ActorCrewRole.ACTOR_CREW_ROLE_GUNNER -> Situation.Turret
            ActorCrewRole.ACTOR_CREW_ROLE_CREW -> Situation.CrewSeat
            else -> Situation.Seated
        }
        else -> Situation.Unknown
    }

    private fun weapons(w: WeaponsFrame): Weapons {
        fun pods(type: CountermeasureType) =
            w.countermeasures.filter { it.type == type }.takeIf { it.isNotEmpty() }?.sumOf { it.amount }
        return Weapons(
            group = w.preset_name,
            list = w.weapons.map { Weapon(it.name, it.is_powered, it.ready_to_fire, it.contained_in_preset) },
            decoys = pods(CountermeasureType.COUNTERMEASURE_TYPE_DECOY),
            noise = pods(CountermeasureType.COUNTERMEASURE_TYPE_NOISE),
            gimbalsLocked = w.settings?.gimbals_locked ?: false,
            staggered = w.settings?.staggered_fire ?: false,
        )
    }
}
