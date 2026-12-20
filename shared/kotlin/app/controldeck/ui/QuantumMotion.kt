package app.controldeck.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.controldeck.model.Quantum
import app.controldeck.style.HeroKind
import app.controldeck.style.HeroKind.*
import kotlin.math.sin
import kotlin.random.Random

/** Only the tunnel draw node observes age. The enclosing instrument layer observes
 * slip, which stays at zero between faults. Active changes only at phase boundaries. */
internal class QuantumMotion(private val kind: HeroKind) {
    private val wear = when (kind) {
        Porcelain -> .09f
        Nacelle -> .14f
        Seed -> .30f
        Filigree -> .36f
        Orbit -> .43f
        Binnacle -> .48f
        Crystal -> .52f
        Armour -> .55f
        Carrier -> .60f
        Cargo -> .62f
        Visor -> .67f
        Jaws -> .78f
        Tool -> .93f
        Salvage -> 1f
    }
    private var entry = false
    private var nextFault = 0f
    private var major = false
    private var duration = 0f
    private var direction = 1f
    private var start = 0f
    var active by mutableStateOf(false)
        private set
    var age by mutableFloatStateOf(-1f)
        private set
    var slip by mutableFloatStateOf(0f)
        private set
    var lane = 0f
        private set
    var flow = 0f
        private set
    var brake = 0f
        private set
    var power = 1f
        private set
    var exiting = false
        private set
    var burst = 0f
        private set
    var collapse = 0f
        private set

    fun begin(jump: Boolean) {
        entry = jump
        exiting = false
        flow = 0f
        brake = 0f
        age = -1f
        nextFault = 2.1f + Random.nextFloat()*2.9f
        start = -1f
        if (entry) fault(.09f, true)
    }

    private fun fault(at: Float, big: Boolean) {
        start = at
        major = big
        duration = (if (big) .22f else .12f) + .075f*wear + .04f*Random.nextFloat()
        lane = .21f + .53f*Random.nextFloat()
        direction = if (Random.nextBoolean()) 1f else -1f
    }

    fun stop() {
        active = false
        entry = false
        age = -1f
        slip = 0f
        start = -1f
    }

    fun advance(t: Float, release: Boolean, drive: Quantum?, demo: Boolean) {
        // A landing/boost edge can restart the collector between two normal ticks.
        if (release == exiting && age >= 0f && t-age < .034f) return
        if (!active) active = true
        val dt = if (age < 0f) 0f else (t-age).coerceIn(0f,.1f)
        if (release && !exiting) fault(.045f, true)
        exiting = release
        if (!release) {
            // DemoFlight compresses a 168 s ETA into twelve seconds of wall time.
            val left = if (demo && drive?.progress != null) (1f-drive.progress)*12f else drive?.etaSeconds ?: 5f
            brake = 1f - left.ease(0f,5f)
            if (t >= nextFault) {
                fault(t, Random.nextFloat() < .14f + wear*.16f)
                nextFault = t + 2.25f + Random.nextFloat()*4.1f
            }
        }
        // Integrate velocity. Multiplying the age of a long jump by a decreasing
        // speed would send the tunnel hundreds of revolutions backwards.
        flow += dt * (1f - .81f*brake) * if (release) 1f-t.ease(0f,.65f) else 1f
        val launch = !release && entry
        collapse = if (launch) 1f-t.ease(.24f,.66f) else 0f
        burst = if (launch) t.ease(.18f,.31f)*(1f-t.ease(.32f,1.05f)) else 0f
        val p = if (start < 0f) 1f else (t-start)/duration
        val kick = p.ease(0f,.22f)*(1f-p.ease(.46f,1f))
        val fault = kick * if (major) .64f + .5f*wear else .47f*wear
        slip = if (kick == 0f) 0f else direction * fault * (1f-1.34f*p.ease(.46f,.71f))
        val sag = if (kind == Salvage || kind == Tool) .96f else .57f
        power = ((.96f + .04f*sin(flow*(3f+wear*5f))) * (1f-sag*fault*wear)).coerceIn(.035f,1f)
        age = t
    }
}
