package app.controldeck.text

import androidx.compose.runtime.staticCompositionLocalOf
import app.controldeck.model.*
import kotlin.math.abs
import kotlin.math.roundToLong

/** English is the default. The player changes it on the Link screen, whatever the tablet's own language is. */
enum class Language(val tag: String, val label: String, val strings: Strings) {
    English("en", "English", EnglishStrings),
    Ukrainian("uk", "Українська", UkrainianStrings),
    Russian("ru", "Русский", RussianStrings);

    companion object {
        /** Accepts a plain tag or a locale with a region, such as ru-RU or uk_UA. Anything else falls back to English. */
        fun of(tag: String?): Language {
            val code = tag?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_')
            return entries.firstOrNull { it.tag == code } ?: English
        }
    }
}

val LocalStrings = staticCompositionLocalOf<Strings> { EnglishStrings }

/**
 * Every word the app itself puts on screen. A new member must be added to every language or the
 * build fails. Names that come from the game (ships, places, weapons, contracts) are shown as received.
 */
interface Strings {
    val tag: String

    val deckName: String
    val crime: String
    val flightData: String
    val pinned: String
    val pinHelp: String
    val doorsUnlocked: String
    val currentStyle: String
    val connection: String

    val navFlight: String
    val navSystems: String
    val navPilot: String
    val navActions: String
    val navStyle: String
    val navLink: String

    val armistice: String

    /** Short state of the data source, for the header. */
    fun link(phase: LinkPhase): String

    /** What to show instead of the instruments, and what the player can do about it. */
    fun noShipTitle(phase: LinkPhase, hasPilot: Boolean): String
    fun noShipHelp(phase: LinkPhase, hasPilot: Boolean): String
    val showDemo: String

    /** Shown for a vehicle that the game names but sends no data for. */
    val notReported: String

    // Flight
    val speed: String
    val heading: String
    val hull: String
    val shield: String
    val shields: String

    /** [index] follows the telemetry order: front, back, left, right. */
    fun shieldFace(index: Int): String
    fun shieldFaceShort(index: Int): String
    val north: String
    val east: String
    val south: String
    val west: String
    fun threat(kind: ThreatKind): String
    val status: String
    val allNormal: String
    fun lamp(id: LampId): String
    fun level(level: LampLevel): String
    fun mode(mode: MasterMode): String
    val changingMode: String
    val gear: String
    val vtol: String
    fun deploy(state: Deploy): String
    val onSurface: String
    val doorsOpen: String
    val doorsClosed: String
    val doorsLocked: String
    val lightsOn: String
    val lightsOff: String
    val reserves: String
    val hydrogen: String
    val quantumFuel: String
    val boost: String
    val boostOn: String
    val altitude: String
    val aboveGround: String
    val verticalSpeed: String
    val gForce: String
    val peak: String
    val quantumDrive: String
    fun quantum(phase: QuantumPhase): String
    val target: String
    val spooling: String
    val calibration: String
    val timeLeft: String

    // Systems
    val power: String
    val flightAssists: String
    val weapons: String
    val weaponGroup: String
    val weaponReady: String
    val weaponNotReady: String
    val weaponNoPower: String
    val decoys: String
    val noise: String
    val gimbals: String
    val gimbalsLocked: String
    val gimbalsFree: String
    val staggeredFire: String
    val on: String
    val off: String
    fun system(id: SystemId): String
    val systemsEmpty: String

    // Pilot
    val vitals: String
    val health: String
    val oxygen: String
    val food: String
    val water: String
    val pulse: String
    val bodyTemperature: String
    val surroundings: String
    val air: String
    val airBreathable: String
    val airNeedsHelmet: String
    val temperature: String
    val pressure: String
    val gravity: String
    val radiation: String
    val balance: String
    val now: String
    fun situation(s: Situation): String
    val place: String
    val placeUnknown: String
    val contract: String
    val contractEmpty: String
    val objectivesDone: String
    fun progress(done: Int, total: Int): String
    val pilotEmpty: String

    // Actions
    val actionsEmpty: String
    val holdToConfirm: String
    val pin: String
    val unpin: String
    fun press(result: PressResult): String

    fun action(id: String): String? = ActionTexts.actions[id]?.let {
        when (tag) {
            "uk" -> it.uk
            "ru" -> it.ru
            else -> it.en
        }
    }
    fun category(id: String): String? = ActionTexts.categories[id]?.let {
        when (tag) {
            "uk" -> it.uk
            "ru" -> it.ru
            else -> it.en
        }
    }
    val otherActions: String

    // Style
    val followShip: String
    val followShipOn: String
    val followShipOff: String

    // Link
    val connectTitle: String
    val connectSteps: List<String>
    val passphrase: String
    val browserSteps: List<String>
    val accessKey: String
    val notLoaded: String
    val allNominal: String
    val quantumShort: String
    val aboutBrowserData: String
    val connect: String
    val demo: String
    val language: String
    val gameLanguage: String
    val gameLanguageMissing: String
    val gameLanguageChoose: String
    val gameLanguageChooseEnglish: String
    val gameLanguageClear: String
    fun gameLanguageReady(file: String, terms: Int): String
    val effects: String
    val aboutTitle: String
    val aboutControl: String
    val aboutData: String
    val aboutUnofficial: String

    fun temperatureValue(value: Float) = "${decimal(value)} °C"
    fun gravityValue(value: Float) = "${decimal(value)} G"
    fun credits(value: Long) = "${grouped(value)} aUEC"

    // Units
    val metersPerSecond: String
    val kilometersPerSecond: String
    val beatsPerMinute: String
    val atmospheres: String
    fun distance(meters: Double): String
    // Flight data changes at 20 Hz. Avoid constructing a Formatter for every sample.
    fun decimal(value: Float): String {
        if (!value.isFinite()) return value.toString()
        val tenths = (abs(value.toDouble()) * 10).roundToLong()
        val sign = if (value < 0 && tenths != 0L) "-" else ""
        val separator = if (tag == "uk" || tag == "ru") ',' else '.'
        return "$sign${tenths / 10}$separator${tenths % 10}"
    }
    fun grouped(value: Long): String {
        // The speed readout can change with every sample. Avoid a Formatter on that path.
        val digits = value.toString()
        val start = if (value < 0) 1 else 0
        if (digits.length - start <= 3) return digits
        val separator = when (tag) {
            "uk" -> '\u2009'
            "ru" -> '\u00A0'
            else -> ','
        }
        return buildString {
            for (i in digits.indices) {
                if (i > start && (digits.length - i) % 3 == 0) append(separator)
                append(digits[i])
            }
        }
    }
    fun percent(ratio: Float): String = "${(ratio * 100).toInt()}%"
    fun clock(seconds: Float): String {
        val t = seconds.toInt()
        return "${t / 60}:${(t % 60).toString().padStart(2, '0')}"
    }

    // Made-up flight for the demo
    val demoPilot: String
    val demoSeat: String
    val demoWeaponGroup: String
    val demoContract: String
    val demoObjective: String
}
