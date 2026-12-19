package app.controldeck.telemetry

import app.controldeck.model.*

/**
 * The game reports the distance left on a quantum jump but not the whole length. The length is the
 * first distance seen after the jump began, so the progress is known only if the deck watched the
 * start. Joining halfway leaves [Quantum.progress] null instead of a guess.
 */
class RouteTracker {
    private var ready = false
    private var length: Double? = null
    private var origin: String? = null
    /** Game time and distance left, over the last second or so. */
    private val way = ArrayDeque<Pair<Long, Double>>()

    /** [at] is the game clock in milliseconds. */
    fun track(quantum: Quantum?, place: String?, at: Long = 0): Quantum? {
        if (quantum == null) {
            ready = false
            length = null
            origin = null
            way.clear()
            return null
        }
        if (quantum.phase != QuantumPhase.Traveling) {
            ready = true
            length = null
            way.clear()
            if (place != null) origin = place
            return if (quantum.phase == QuantumPhase.Aligning) quantum.copy(origin = origin) else quantum
        }
        val left = quantum.distanceMeters
        if (ready && length == null && left != null && left > 0) length = left
        val total = length
        return quantum.copy(
            origin = if (ready) origin else null,
            progress = if (total != null && left != null) (1 - left / total).toFloat().coerceIn(0f, 1f) else null,
            metersPerSecond = speed(left, at),
        )
    }

    private fun speed(left: Double?, at: Long): Double? {
        if (left == null) {
            way.clear()
            return null
        }
        if (way.lastOrNull()?.first != at) way.addLast(at to left)
        while (way.size > 2 && at - way[1].first >= 1_000) way.removeFirst()
        val (since, then) = way.first()
        return if (at - since >= 250) ((then - left) * 1000 / (at - since)).takeIf { it > 0 } else null
    }
}

/**
 * Turns ship state into things the pilot must see at once. A hit lasts one frame in telemetry, which
 * nobody can notice, so each event is held for a moment. The side of a hit is the shield face that
 * lost the most in the last moment; when no face dropped, the side stays unknown.
 */
class ThreatTracker {
    private class Sample(val at: Long, val faces: List<Float>)

    private var shipId: String? = null
    private val samples = ArrayDeque<Sample>()
    private var hull: Float? = null
    private val until = HashMap<ThreatKind, Long>()
    private var hitFace: Int? = null
    private var downFace: Int? = null

    fun next(ship: Ship?, now: Long): List<Threat> {
        if (ship == null) {
            reset(null)
            return emptyList()
        }
        if (ship.className != shipId || samples.lastOrNull()?.faces?.size?.let { it != ship.shieldFaces.size } == true) reset(ship.className)

        fun lit(id: LampId, vararg levels: LampLevel) = ship.lamps.any { it.id == id && it.level in levels }

        if (lit(LampId.Missile, LampLevel.Minor, LampLevel.Major)) hold(ThreatKind.Missile, now, 600)
        // The game lights this lamp on every touchdown too. Slow and with the gear down, the ground is the plan.
        val landing = ship.landed || (ship.gear == Deploy.Deployed || ship.gear == Deploy.Deploying) && ship.speed < LANDING_SPEED
        if (!landing && lit(LampId.Proximity, LampLevel.Major)) hold(ThreatKind.Collision, now, 600)

        if (lit(LampId.Hit, LampLevel.Minor, LampLevel.Major)) {
            hold(ThreatKind.Hit, now, HIT_HOLD)
            hardestHit(ship.shieldFaces)?.let { hitFace = it }
        }

        samples.lastOrNull()?.let { last ->
            ship.shieldFaces.forEachIndexed { i, value ->
                if (value <= EMPTY && last.faces[i] > EMPTY && !ship.shieldsOff) {
                    downFace = i
                    hold(ThreatKind.ShieldDown, now, 2_500)
                }
            }
        }

        val before = hull
        if (ship.hull != null && before != null && ship.hull < HULL_CRITICAL && ship.hull < before) hold(ThreatKind.HullCritical, now, 4_000)
        hull = ship.hull

        samples.addLast(Sample(now, ship.shieldFaces))
        while (samples.size > 1 && now - samples.first().at > WINDOW) samples.removeFirst()

        if (ship.shieldsOff) until.remove(ThreatKind.ShieldDown)
        val active = ThreatKind.entries.filter { (until[it] ?: 0) > now }
        if (ThreatKind.Hit !in active) hitFace = null
        return active.map {
            Threat(it, when (it) { ThreatKind.Hit -> hitFace; ThreatKind.ShieldDown -> downFace; else -> null })
        }
    }

    private fun hardestHit(faces: List<Float>): Int? {
        val best = faces.indices.maxByOrNull { i -> samples.maxOfOrNull { it.faces[i] - faces[i] } ?: 0f } ?: return null
        return best.takeIf { (samples.maxOfOrNull { s -> s.faces[best] - faces[best] } ?: 0f) >= 0.01f }
    }

    private fun hold(kind: ThreatKind, now: Long, millis: Long) {
        until[kind] = maxOf(until[kind] ?: 0, now + millis)
    }

    private fun reset(id: String?) {
        shipId = id
        samples.clear()
        until.clear()
        hull = null
        hitFace = null
        downFace = null
    }

    private companion object {
        const val WINDOW = 400L
        const val HIT_HOLD = 1_200L
        const val EMPTY = 0.02f
        const val HULL_CRITICAL = 0.25f
        const val LANDING_SPEED = 25f
    }
}
