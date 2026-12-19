package app.controldeck.ui

import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import app.controldeck.model.Quantum
import app.controldeck.model.QuantumPhase
import app.controldeck.model.Ship
import app.controldeck.text.Strings
import kotlin.math.roundToInt

/**
 * Split a telemetry sample once, before Compose observes it. Updating heading cannot invalidate
 * the shield geometry, fuel, altimeter or their semantics. The whole ship is for discrete flags.
 */
@Stable
internal class Flight(private val str: Strings, initial: Ship?) : State<Ship?> {
    private val current = mutableStateOf<Ship?>(null)
    override val value get() = current.value
    val speed = mutableStateOf("")
    private var lastSpeed: Int? = null
    val heading = mutableStateOf("")
    val hull = mutableStateOf<Float?>(null)
    val faces = List(4) { Face() }
    val hydrogen = mutableStateOf<Float?>(null)
    val quantumFuel = mutableStateOf<Float?>(null)
    val boost = mutableStateOf<Float?>(null)
    val quantum = mutableStateOf<Quantum?>(null)
    val altitude = mutableStateOf<String?>(null)
    val radarAltitude = mutableStateOf<String?>(null)
    val vertical = mutableStateOf<String?>(null)
    val force = mutableStateOf<String?>(null)

    class Face {
        val level = mutableStateOf<Float?>(null)
        val falling = mutableStateOf(false)
        private var until = 0L

        fun sample(next: Float?, now: Long, reset: Boolean) {
            val old = level.value
            if (reset || old == null || next == null || next > old) until = 0
            else if (next < old) until = now + 480
            falling.value = now < until
            level.value = next
        }
    }

    init { update(initial) }

    fun update(ship: Ship?) {
        val old = current.value
        if (ship === old) return
        current.value = ship
        if (ship == null) return
        // The flight computer freezes the conventional speed at quantum entry.
        val velocity = if (ship.quantum?.phase == QuantumPhase.Traveling) {
            ship.quantum.metersPerSecond?.takeIf { it.isFinite() }?.let { (it / 1000).roundToInt() }
        } else ship.speed.roundToInt()
        if (velocity != lastSpeed) {
            lastSpeed = velocity
            speed.value = velocity?.toString().orEmpty()
        }
        val bearing = ship.heading.roundToInt()
        if (old?.heading?.roundToInt() != bearing) {
            heading.value = "${str.heading}  ${Math.floorMod(bearing, 360)}°"
        }
        hull.value = ship.hull
        val reset = old?.className != ship.className || old.shieldFaces.size != ship.shieldFaces.size
        val now = SystemClock.elapsedRealtime()
        for (i in faces.indices) {
            // No level at all while the shields are off: an empty frame and the word "off", not a red zero.
            val level = if (ship.shieldsOff) null
                else if (i == 0 && ship.shieldFaces.isEmpty()) ship.shieldLevel else ship.shieldFaces.getOrNull(i)
            faces[i].sample(level, now, reset)
        }
        hydrogen.value = ship.hydrogen
        quantumFuel.value = ship.quantumFuel
        boost.value = ship.boostReserve
        quantum.value = ship.quantum
        if (old == null || old.altitude != ship.altitude) altitude.value = ship.altitude?.let { str.distance(it.toDouble()) }
        if (old == null || old.radarAltitude != ship.radarAltitude) radarAltitude.value = ship.radarAltitude?.let { str.distance(it.toDouble()) }
        if (old?.verticalSpeed != ship.verticalSpeed) vertical.value = "${str.decimal(ship.verticalSpeed)} ${str.metersPerSecond}"
        if (old == null || old.g != ship.g || old.gPeak != ship.gPeak) {
            val g = ship.g?.let(str::decimal)
            val peak = ship.gPeak?.let { "${str.peak} ${str.decimal(it)}" }
            force.value = when {
                g == null -> peak
                peak == null -> g
                else -> "$g · $peak"
            }
        }
    }
}
