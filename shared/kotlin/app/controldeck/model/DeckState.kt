package app.controldeck.model

/** Where the numbers on screen come from, and whether they can be trusted right now. */
enum class LinkPhase {
    Connecting, Live, Stale, Demo, NeedsPassphrase, WrongPassphrase, GameNotReachable,
    /** Only in the browser: Control Deck Link on the PC does not answer, or does not accept the access key. */
    PcNotReachable, KeyRefused,
}

enum class Deploy { Unknown, Retracted, Deploying, Deployed, Retracting }
enum class MasterMode { Unknown, Nav, Scm, Stealth }
enum class QuantumPhase { Unknown, Off, Idle, Aligning, Traveling, Cooldown }
enum class LampLevel { Unknown, Nominal, Off, Minor, Major }
enum class LampId { Power, Weapons, Thrusters, Shields, Cooling, QuantumDrive, Radar, Proximity, Hit, Missile }
enum class SystemId {
    PowerPlant, Engines, Weapons, ShieldGenerators, Coolers, Sensors, LifeSupport, Gravity, ShieldEmitters,
    Coupled, GSafe, Esp, GravityCompensation, WindCompensation, CruiseControl, SpeedLimiter, ProximityAssist, LandingAssist, Stability,
}
enum class Situation { Unknown, OnFoot, Eva, Seated, Piloting, Turret, CrewSeat }

/** What happened to a key press. */
enum class PressResult(val ok: Boolean) {
    Done(true), DemoOnly(true), HoldToConfirm(false), UnknownAction(false), NotAvailable(false), TooFast(false),
    HoldNotAllowed(false), Blocked(false), WrongPassphrase(false), NoConnection(false), Failed(false),
}

enum class ShipKind { Unknown, Spaceship, Ground, Gravlev, Boat }

data class Lamp(val id: LampId, val level: LampLevel, val flashing: Boolean = false)

/** [available] = the ship has this system; [active] = it is on. */
data class Toggle(val id: SystemId, val available: Boolean, val active: Boolean)

data class Quantum(
    val phase: QuantumPhase,
    val spool: Float,
    val calibration: Float,
    val destination: String? = null,
    val etaSeconds: Float? = null,
    val distanceMeters: Double? = null,
    /** Share of the jump already flown. Null when the deck did not see the jump begin. */
    val progress: Float? = null,
    /** Where the jump began, when known. */
    val origin: String? = null,
    /**
     * How fast the way is really shrinking. During a jump the game freezes the ship's own speed at the
     * value it had on entry, so that number must not be shown while this phase is Traveling.
     */
    val metersPerSecond: Double? = null,
)

/** Most urgent first. */
enum class ThreatKind { Missile, Collision, HullCritical, Hit, ShieldDown }

/** Something the pilot must see now. [face] is a shield face index (front, back, left, right) when the side is known. */
data class Threat(val kind: ThreatKind, val face: Int? = null)

/** Every ratio is 0..1. A null means the ship does not report that value, so do not draw it as zero. */
data class Ship(
    val name: String,
    val className: String,
    val manufacturer: String,
    val kind: ShipKind = ShipKind.Spaceship,
    val lights: Boolean = false,
    val doorsOpen: Boolean? = null,
    val doorsLocked: Boolean? = null,
    val shieldLevel: Float? = null,
    /** 1 value = bubble, 2 = front/back, 4 = front/back/left/right, in that order. */
    val shieldFaces: List<Float> = emptyList(),
    val hull: Float? = null,
    val mode: MasterMode? = null,
    val modeReady: Boolean = true,
    val lamps: List<Lamp> = emptyList(),
    val power: List<Toggle> = emptyList(),
    val assists: List<Toggle> = emptyList(),
    val landed: Boolean = false,
    val gear: Deploy? = null,
    val vtol: Deploy? = null,
    val speed: Float = 0f,
    val hydrogen: Float = 0f,
    val quantumFuel: Float? = null,
    val g: Float? = null,
    val gPeak: Float? = null,
    val boostEngaged: Boolean = false,
    val boostReserve: Float? = null,
    val boostCritical: Boolean = false,
    val altitude: Float? = null,
    /** Null in open space, where there is no ground below. */
    val radarAltitude: Float? = null,
    val verticalSpeed: Float = 0f,
    val atmosphere: Float = 0f,
    val heading: Float = 0f,
    val quantum: Quantum? = null,
    /**
     * False when the game only tells which vehicle this is and sends none of its instruments. Every
     * other value is then just a default and must not be shown.
     */
    val reported: Boolean = true,
) {
    /**
     * In NAV mode the game switches the shields off and reports every face as 0. That is not a lost
     * shield, so it must not look or sound like one.
     */
    val shieldsOff: Boolean get() = lamps.any { it.id == LampId.Shields && it.level == LampLevel.Off }
}

data class Vital(val current: Float, val max: Float) {
    val ratio: Float get() = if (max > 0f) (current / max).coerceIn(0f, 1f) else 0f
}

data class Contract(
    val title: String,
    val giver: String,
    val objective: String?,
    val done: Int,
    val total: Int,
    val endsAtMillis: Long?,
)

data class Pilot(
    val name: String,
    val situation: Situation,
    val seat: String,
    val credits: Long,
    val crimeStat: Int,
    /** Outermost first: system, planet, moon, place. */
    val location: List<String>,
    val jurisdiction: String?,
    val armistice: Boolean,
    val health: Vital,
    val oxygen: Vital,
    val hunger: Vital,
    val thirst: Vital,
    val bodyTemperature: Vital,
    val heartRate: Float,
    val gravity: Float,
    val pressure: Float,
    val outsideTemperature: Float,
    val radiation: Float,
    val breathable: Boolean,
    val contract: Contract? = null,
)

data class Weapon(val name: String, val powered: Boolean, val ready: Boolean, val inGroup: Boolean)

data class Weapons(
    val group: String,
    val list: List<Weapon>,
    val decoys: Int?,
    val noise: Int?,
    val gimbalsLocked: Boolean,
    val staggered: Boolean,
)

data class DeckAction(val id: String, val category: String, val holdable: Boolean)

data class DeckState(
    val link: LinkPhase = LinkPhase.Connecting,
    val inGame: Boolean = false,
    val ship: Ship? = null,
    val pilot: Pilot? = null,
    val weapons: Weapons? = null,
    /** Active now, most urgent first. */
    val threats: List<Threat> = emptyList(),
)
