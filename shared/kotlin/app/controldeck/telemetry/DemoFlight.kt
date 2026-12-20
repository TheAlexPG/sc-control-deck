package app.controldeck.telemetry

import app.controldeck.uptime
import app.controldeck.model.*
import app.controldeck.text.Strings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** A scripted one-minute flight for looking at the deck without the game. The header always says it is a demo. */
object DemoFlight {
    private data class Hull(val name: String, val className: String, val maker: String, val faces: Int, val kind: ShipKind = ShipKind.Spaceship)

    private val hulls = mapOf(
        "rsi" to Hull("RSI Constellation Andromeda", "RSI_Constellation_Andromeda", "Roberts Space Industries", 4),
        "aegis" to Hull("Aegis Hammerhead", "AEGS_Hammerhead", "Aegis Dynamics", 4),
        "anvil" to Hull("Anvil F7C Hornet Mk II", "ANVL_Hornet_F7C_Mk2", "Anvil Aerospace", 2),
        "drake" to Hull("Drake Cutlass Black", "DRAK_Cutlass_Black", "Drake Interplanetary", 2),
        "origin" to Hull("Origin 600i Explorer", "ORIG_600i", "Origin Jumpworks", 4),
        "crusader" to Hull("Crusader C2 Hercules", "CRUS_Starlifter_C2", "Crusader Industries", 4),
        "misc" to Hull("MISC Freelancer MAX", "MISC_Freelancer_MAX", "Musashi Industrial & Starflight Concern", 2),
        "mirai" to Hull("Mirai Fury", "MRAI_Fury", "Mirai", 1),
        "argo" to Hull("Argo MOLE", "ARGO_MOLE", "Argo Astronautics", 4),
        "outland" to Hull("C.O. Nomad", "CNOU_Nomad", "Consolidated Outland", 1),
        "xian" to Hull("Aopoa San'tok.yāi", "XNAA_SanTokYai", "Aopoa", 2),
        "esperia" to Hull("Esperia Prowler", "ESPR_Prowler", "Esperia", 2),
        "banu" to Hull("Banu Defender", "BANU_Defender", "Banu", 2),
        "greycat" to Hull("Greycat ROC", "GRIN_ROC", "Greycat Industrial", 0, ShipKind.Ground),
    )

    val actions: List<DeckAction> = KnownActions.all

    fun states(styleId: () -> String, strings: () -> Strings): Flow<DeckState> = flow {
        val start = uptime()
        while (true) {
            emit(at((uptime() - start) / 1e3f, styleId(), strings()))
            delay(50)
        }
    }

    private fun ramp(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
    private fun wave(t: Float, period: Float) = sin(2 * PI * t / period).toFloat()

    /** The same second always gives the same state. */
    fun at(seconds: Float, styleId: String, strings: Strings): DeckState {
        val hull = hulls[styleId] ?: hulls.getValue("rsi")
        val t = seconds % 60f
        val up = ramp(t, 4f, 12f) * (1 - ramp(t, 52f, 59f))
        val jump = t in 36f..50f
        val fight = ramp(t, 14f, 16f) * (1 - ramp(t, 30f, 34f))
        fun face(i: Int) = (1f - fight * (0.35f + 0.25f * i) - fight * 0.22f * max(0f, wave(t + i * 1.7f, 5f))).coerceIn(0f, 1f)
        val faces = List(hull.faces) { face(it) }
        val shield = if (faces.isEmpty()) null else faces.average().toFloat()
        val hit = fight > 0.5f && wave(t, 3f) > 0.4f
        val lamp = { id: LampId, level: LampLevel, flash: Boolean -> Lamp(id, level, flash) }
        val n = LampLevel.Nominal
        val ship = Ship(
            name = hull.name, className = hull.className, manufacturer = hull.maker, kind = hull.kind,
            lights = t < 14f || t > 50f, doorsOpen = t < 2f, doorsLocked = t > 3f,
            shieldLevel = shield, shieldFaces = faces,
            hull = 1f - 0.18f * ramp(t, 20f, 32f),
            mode = if (t in 13f..34f) MasterMode.Scm else MasterMode.Nav,
            modeReady = t !in 13f..15f && t !in 34f..35.5f,
            lamps = listOf(
                lamp(LampId.Power, n, false), lamp(LampId.Weapons, if (t in 13f..34f) n else LampLevel.Off, false),
                lamp(LampId.Thrusters, n, false),
                lamp(LampId.Shields, if (t !in 13f..34f) LampLevel.Off else if ((shield ?: 1f) < 0.45f) LampLevel.Minor else n, false),
                lamp(LampId.Cooling, if (t in 26f..33f) LampLevel.Minor else n, false),
                lamp(LampId.QuantumDrive, if (t in 13f..34f) LampLevel.Off else n, false),
                lamp(LampId.Radar, n, false), lamp(LampId.Proximity, if (t < 8f || t > 54f) LampLevel.Minor else n, false),
                lamp(LampId.Hit, if (hit) LampLevel.Major else n, hit),
                lamp(LampId.Missile, if (t in 22f..25f) LampLevel.Major else n, t in 22f..25f),
            ),
            power = listOf(
                Toggle(SystemId.PowerPlant, true, true), Toggle(SystemId.Engines, true, true), Toggle(SystemId.Weapons, true, t in 13f..34f),
                Toggle(SystemId.ShieldGenerators, true, t in 13f..34f), Toggle(SystemId.Coolers, true, true), Toggle(SystemId.Sensors, true, true),
                Toggle(SystemId.LifeSupport, true, true), Toggle(SystemId.Gravity, true, true), Toggle(SystemId.ShieldEmitters, true, t in 13f..34f),
            ),
            assists = listOf(
                Toggle(SystemId.Coupled, true, true), Toggle(SystemId.GSafe, true, fight < 0.5f), Toggle(SystemId.Esp, true, true),
                Toggle(SystemId.GravityCompensation, true, true), Toggle(SystemId.WindCompensation, true, true),
                Toggle(SystemId.CruiseControl, true, false), Toggle(SystemId.SpeedLimiter, true, t < 13f),
                Toggle(SystemId.ProximityAssist, true, true), Toggle(SystemId.LandingAssist, true, t < 10f), Toggle(SystemId.Stability, true, true),
            ),
            landed = t < 4f || t > 59f,
            gear = if (hull.kind == ShipKind.Ground) null else when { t < 10f -> Deploy.Deployed; t < 12f -> Deploy.Retracting; t < 52f -> Deploy.Retracted; t < 54f -> Deploy.Deploying; else -> Deploy.Deployed },
            vtol = null,
            speed = up * (190f + 45f * wave(t, 11f)) + if (jump) 620f * min(1f, (t - 36f) / 4f) else 0f,
            hydrogen = 0.92f - t * 0.004f,
            quantumFuel = if (hull.kind == ShipKind.Ground) null else 0.81f - 0.16f * ramp(t, 38f, 50f),
            g = 1f + fight * (2.6f + 2.2f * wave(t, 4f)), gPeak = if (t < 14f) 1.2f else 5.8f,
            boostEngaged = fight > 0.5f && wave(t, 6f) > 0.5f,
            boostReserve = 1f - fight * (0.5f + 0.35f * wave(t, 9f)), boostCritical = false,
            altitude = if (jump) null else up * 700f, radarAltitude = if (jump) null else up * 680f,
            verticalSpeed = if (t in 4f..12f) 85f else if (t in 52f..59f) -97f else if (up == 1f) 0.4f * wave(t, 8f) else 0f,
            atmosphere = 1.1f * (1 - up), heading = (t * 6f + 12f * wave(t, 13f) + 360f) % 360f,
            quantum = if (hull.kind == ShipKind.Ground) null else when {
                t in 13f..34f -> Quantum(QuantumPhase.Off, 0f, 0f)
                t in 35f..38f -> Quantum(QuantumPhase.Aligning, ramp(t, 35f, 37f), ramp(t, 35.5f, 38f), "Crusader", origin = "Hurston")
                t in 38f..50f -> Quantum(QuantumPhase.Traveling, 1f, 1f, "Crusader", (50f - t) * 14f, (50f - t) * 2.1e9, (t - 38f) / 12f, "Hurston", 2.1e9)
                t in 50f..53f -> Quantum(QuantumPhase.Cooldown, 0f, 0f)
                else -> Quantum(QuantumPhase.Idle, 0f, 0f)
            },
        )
        val pilot = Pilot(
            name = strings.demoPilot, situation = Situation.Piloting, seat = strings.demoSeat, credits = 1_284_500, crimeStat = 0,
            location = if (jump) listOf("Stanton") else listOf("Stanton", "Hurston", "Lorville"),
            jurisdiction = if (jump) "UEE" else "Hurston Dynamics", armistice = t < 10f || t > 54f,
            health = Vital(100f, 100f), oxygen = Vital(97f, 100f), hunger = Vital(62f, 100f), thirst = Vital(38f, 100f),
            bodyTemperature = Vital(36.8f, 42f), heartRate = 72f + 48f * fight, gravity = if (jump) 0f else 0.9f, pressure = if (jump) 0f else 0.98f,
            outsideTemperature = if (jump) -120f else 31f, radiation = 0f, breathable = !jump,
            contract = Contract(strings.demoContract, "Covalex Shipping", strings.demoObjective, 1, 4, null),
        )
        val weapons = Weapons(
            group = strings.demoWeaponGroup,
            list = listOf("CF-337 Panther", "CF-337 Panther", "M6A Cannon", "M6A Cannon").mapIndexed { i, it -> Weapon(it, t in 13f..34f, t in 15f..34f, i < 2 || fight > 0f) },
            decoys = 24 - (8 * ramp(t, 22f, 25f)).toInt(), noise = 8 - (2 * ramp(t, 22f, 25f)).toInt(), gimbalsLocked = false, staggered = true,
        )
        return DeckState(LinkPhase.Demo, true, ship, pilot, if (hull.kind == ShipKind.Ground) null else weapons)
    }
}
