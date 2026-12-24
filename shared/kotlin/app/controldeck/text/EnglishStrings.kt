package app.controldeck.text

import app.controldeck.model.*
import kotlin.math.roundToLong

object EnglishStrings : Strings {
    override val tag = "en"

    override val deckName = "Control Deck"
    override val crime = "Crime rating"
    override val flightData = "Flight data"
    override val pinned = "Flight keys"
    override val pinHelp = "Tap a star to add or remove a flight key. The ninth replaces the oldest."
    override val doorsUnlocked = "Doors unlocked"
    override val currentStyle = "Current style"
    override val connection = "Connection"

    override val navFlight = "Flight"
    override val navSystems = "Systems"
    override val navPilot = "Pilot"
    override val navActions = "Actions"
    override val navStyle = "Style"
    override val navLink = "Link"

    override val armistice = "armistice zone"

    override fun link(phase: LinkPhase) = when (phase) {
        LinkPhase.Live -> "Game linked"
        LinkPhase.Demo -> "Demo"
        LinkPhase.Connecting -> "Connecting"
        LinkPhase.Stale -> "Data frozen"
        LinkPhase.NeedsPassphrase -> "Passphrase needed"
        LinkPhase.WrongPassphrase -> "Wrong passphrase"
        LinkPhase.GameNotReachable -> "No game"
        LinkPhase.PcNotReachable -> "No PC"
        LinkPhase.KeyRefused -> "Key refused"
    }

    override fun noShipTitle(phase: LinkPhase, hasPilot: Boolean) = when (phase) {
        LinkPhase.Live -> if (hasPilot) "Waiting for a ship" else "The game is in a menu"
        LinkPhase.NeedsPassphrase -> "Passphrase needed"
        LinkPhase.WrongPassphrase -> "The game refused the passphrase"
        LinkPhase.GameNotReachable -> "The game is not answering"
        LinkPhase.PcNotReachable -> "The PC is not answering"
        LinkPhase.KeyRefused -> "This access key is not valid any more"
        LinkPhase.Stale -> "Data frozen"
        LinkPhase.Connecting, LinkPhase.Demo -> "Connecting to the game"
    }

    override fun noShipHelp(phase: LinkPhase, hasPilot: Boolean) = when (phase) {
        LinkPhase.Live -> if (hasPilot) "Take the pilot seat and the instruments come alive." else "The instruments wake up when the world has loaded."
        LinkPhase.NeedsPassphrase -> "Open Link and enter the passphrase from the game settings."
        LinkPhase.WrongPassphrase -> "Check the passphrase in the game settings and enter it again in Link."
        LinkPhase.GameNotReachable -> "Start the game, turn on Game Telemetry and check the USB cable."
        LinkPhase.PcNotReachable -> "Start Control Deck Link on the PC, turn on sharing and stay on the same network."
        LinkPhase.KeyRefused -> "Scan the QR code in Control Deck Link again."
        LinkPhase.Stale -> "The game has stopped sending frames."
        LinkPhase.Connecting, LinkPhase.Demo -> "This takes a moment."
    }

    override val showDemo = "Show demo"
    override val notReported = "The game shares no instruments for this vehicle. Keys still work."

    override val speed = "Speed"
    override val heading = "Heading"
    override val hull = "Hull"
    override val shield = "Shield"
    override val shields = "Shields"
    override fun shieldFace(index: Int) = when (index) { 0 -> "Front"; 1 -> "Back"; 2 -> "Left"; else -> "Right" }
    override fun shieldFaceShort(index: Int) = when (index) { 0 -> "F"; 1 -> "B"; 2 -> "L"; else -> "R" }
    override val north = "N"
    override val east = "E"
    override val south = "S"
    override val west = "W"
    override fun threat(kind: ThreatKind) = when (kind) {
        ThreatKind.Missile -> "Missile"
        ThreatKind.Collision -> "Collision"
        ThreatKind.HullCritical -> "Hull critical"
        ThreatKind.Hit -> "Hit"
        ThreatKind.ShieldDown -> "Shield down"
    }

    override val status = "Status"
    override val allNormal = "All systems normal"

    override fun lamp(id: LampId) = when (id) {
        LampId.Power -> "Power"
        LampId.Weapons -> "Weapons"
        LampId.Thrusters -> "Thrusters"
        LampId.Shields -> "Shields"
        LampId.Cooling -> "Cooling"
        LampId.QuantumDrive -> "Quantum drive"
        LampId.Radar -> "Radar"
        LampId.Proximity -> "Proximity"
        LampId.Hit -> "Hit"
        LampId.Missile -> "Missile"
    }

    override fun level(level: LampLevel) = when (level) {
        LampLevel.Nominal -> "normal"
        LampLevel.Off -> "off"
        LampLevel.Minor -> "caution"
        LampLevel.Major -> "warning"
        LampLevel.Unknown -> "no data"
    }

    override fun mode(mode: MasterMode) = when (mode) {
        MasterMode.Nav -> "NAV"
        MasterMode.Scm -> "SCM"
        MasterMode.Stealth -> "Stealth"
        MasterMode.Unknown -> "no data"
    }

    override val changingMode = "changing"
    override val gear = "Gear"
    override val vtol = "VTOL"

    override fun deploy(state: Deploy) = when (state) {
        Deploy.Deployed -> "down"
        Deploy.Retracted -> "up"
        Deploy.Deploying -> "lowering"
        Deploy.Retracting -> "raising"
        Deploy.Unknown -> "no data"
    }

    override val onSurface = "Landed"
    override val doorsOpen = "Doors open"
    override val doorsClosed = "Doors closed"
    override val doorsLocked = "Doors locked"
    override val lightsOn = "Lights on"
    override val lightsOff = "Lights off"
    override val reserves = "Reserves"
    override val hydrogen = "Hydrogen"
    override val quantumFuel = "Quantum fuel"
    override val boost = "Boost"
    override val boostOn = "Boost engaged"
    override val altitude = "Altitude"
    override val aboveGround = "Above ground"
    override val verticalSpeed = "Vertical"
    override val gForce = "G-force"
    override val peak = "peak"
    override val quantumDrive = "Quantum travel"

    override fun quantum(phase: QuantumPhase) = when (phase) {
        QuantumPhase.Off -> "Drive off"
        QuantumPhase.Idle -> "Ready"
        QuantumPhase.Aligning -> "Aligning"
        QuantumPhase.Traveling -> "Travelling"
        QuantumPhase.Cooldown -> "Cooling down"
        QuantumPhase.Unknown -> "No data"
    }

    override val target = "Target"
    override val spooling = "Spool"
    override val calibration = "Calibration"
    override val timeLeft = "Arrival in"

    override val power = "Power"
    override val flightAssists = "Flight assists"
    override val weapons = "Weapons"
    override val weaponGroup = "Group"
    override val weaponReady = "ready"
    override val weaponNotReady = "not ready"
    override val weaponNoPower = "no power"
    override val decoys = "Decoys"
    override val noise = "Noise"
    override val gimbals = "Gimbals"
    override val gimbalsLocked = "locked"
    override val gimbalsFree = "free"
    override val staggeredFire = "Staggered fire"
    override val on = "on"
    override val off = "off"

    override fun system(id: SystemId) = when (id) {
        SystemId.PowerPlant -> "Power plant"
        SystemId.Engines -> "Engines"
        SystemId.Weapons -> "Weapons"
        SystemId.ShieldGenerators -> "Shields"
        SystemId.Coolers -> "Coolers"
        SystemId.Sensors -> "Radar"
        SystemId.LifeSupport -> "Life support"
        SystemId.Gravity -> "Gravity"
        SystemId.ShieldEmitters -> "Shield emitters"
        SystemId.Coupled -> "Coupled mode"
        SystemId.GSafe -> "G-Safe"
        SystemId.Esp -> "ESP"
        SystemId.GravityCompensation -> "Gravity compensation"
        SystemId.WindCompensation -> "Wind compensation"
        SystemId.CruiseControl -> "Cruise control"
        SystemId.SpeedLimiter -> "Speed limiter"
        SystemId.ProximityAssist -> "Proximity assist"
        SystemId.LandingAssist -> "Landing proximity assist"
        SystemId.Stability -> "Stability assist"
    }

    override val systemsEmpty = "Ship systems appear when you are in the pilot seat."

    override val vitals = "Vitals"
    override val health = "Health"
    override val oxygen = "Oxygen"
    override val food = "Food"
    override val water = "Water"
    override val pulse = "Heart rate"
    override val bodyTemperature = "Body temperature"
    override val surroundings = "Surroundings"
    override val air = "Air"
    override val airBreathable = "breathable"
    override val airNeedsHelmet = "helmet needed"
    override val temperature = "Temperature"
    override val pressure = "Pressure"
    override val gravity = "Gravity"
    override val radiation = "Radiation"
    override val balance = "Balance"
    override val now = "Now"

    override fun situation(s: Situation) = when (s) {
        Situation.OnFoot -> "On foot"
        Situation.Eva -> "EVA"
        Situation.Seated -> "Seated"
        Situation.Piloting -> "Piloting"
        Situation.Turret -> "In a turret"
        Situation.CrewSeat -> "At a crew station"
        Situation.Unknown -> "No data"
    }

    override val place = "Location"
    override val placeUnknown = "Unknown"
    override val contract = "Contract"
    override val contractEmpty = "Track a contract in mobiGlas and it appears here."
    override val objectivesDone = "Objectives done"
    override fun progress(done: Int, total: Int) = "$done of $total"
    override val pilotEmpty = "Pilot data appears when you enter the game world."

    override val actionsEmpty = "The game has not shared its actions yet. Turn on Game Telemetry Actions in its settings."
    override val holdToConfirm = "hold"
    override val pin = "Pin"
    override val unpin = "Unpin"

    override fun press(result: PressResult) = when (result) {
        PressResult.Done -> "Done"
        PressResult.DemoOnly -> "Demo, no game"
        PressResult.HoldToConfirm -> "Hold to confirm"
        PressResult.UnknownAction -> "Unknown to the game"
        PressResult.NotAvailable -> "Not available now"
        PressResult.TooFast -> "Too fast, wait"
        PressResult.HoldNotAllowed -> "Cannot be held"
        PressResult.Blocked -> "Blocked by the game"
        PressResult.WrongPassphrase -> "Wrong passphrase"
        PressResult.NoConnection -> "No link to the game"
        PressResult.Failed -> "Failed"
    }

    override val otherActions = "Other"

    override val followShip = "Follow the ship"
    override val followShipOn = "The style changes by itself when you board another maker's ship."
    override val followShipOff = "The style is fixed. Press Follow the ship to let it change by itself again."

    override val connectTitle = "Connect the game"
    override val connectSteps = listOf(
        "On the PC, start Control Deck Link.",
        "In the game: Options, Comms, FOIP, VR & Head Tracking.",
        "Turn on Game Telemetry and Game Telemetry Actions.",
        "Paste the passphrase from that page into Control Deck Link, or type it here.",
    )
    override val passphrase = "Passphrase"
    override val browserSteps = listOf(
        "On the PC, start Control Deck Link and turn on sharing.",
        "In the game: Options, Comms, FOIP, VR & Head Tracking. Turn on Game Telemetry and Game Telemetry Actions.",
        "Paste the game's passphrase into Control Deck Link.",
        "Scan the QR code with this device. On an iPad, Share and Add to Home Screen open the deck full screen.",
    )
    override val notLoaded = "Control Deck could not be loaded from the PC. Check that sharing is on, then reload the page."
    override val allNominal = "All systems nominal"
    override val quantumShort = "Quantum"
    override val accessKey = "Access key"
    override val aboutBrowserData = "Data travels inside your home network between the PC and this device and goes nowhere else. The connection is not encrypted. The game's passphrase stays on the PC."
    override val connect = "Connect"
    override val demo = "Demo"
    override val language = "Language"
    override val gameLanguage = "Game localization"
    override val gameLanguageMissing = "No game global.ini found. Copy it to the tablet or choose the file."
    override val gameLanguageChoose = "Choose global.ini"
    override val gameLanguageChooseEnglish = "Choose English global.ini"
    override val gameLanguageClear = "Clear"
    override fun gameLanguageReady(file: String, terms: Int) = "Using {file}: {terms} game strings".replace("{file}", file).replace("{terms}", grouped(terms.toLong()))
    override val effects = "Display effects"
    override val aboutTitle = "About"
    override val aboutControl = "Control Deck reads the game through the official Telemetry API and sends an action only when you press a key."
    override val aboutData = "Data travels over the USB cable between the PC and the tablet and goes nowhere else. The tablet stores only the passphrase and your settings."
    override val aboutUnofficial = "Unofficial fan project. Not endorsed or supported by Roberts Space Industries or Cloud Imperium Games."

    override val metersPerSecond = "m/s"
    override val kilometersPerSecond = "km/s"
    override val beatsPerMinute = "bpm"
    override val atmospheres = "atm"

    override fun distance(meters: Double): String = when {
        meters >= 1e9 -> "${decimal((meters / 1e9).toFloat())} M km"
        meters >= 1e6 -> "${grouped((meters / 1e3).roundToLong())} km"
        meters >= 1e3 -> "${decimal((meters / 1e3).toFloat())} km"
        else -> "${meters.roundToLong()} m"
    }

    override val demoPilot = "Demo pilot"
    override val demoSeat = "Pilot seat"
    override val demoWeaponGroup = "All weapons"
    override val demoContract = "Medical supply run"
    override val demoObjective = "Pick up 3 crates in Lorville"
}
