package app.controldeck

import kotlin.time.TimeSource

private val start = TimeSource.Monotonic.markNow()

/** Milliseconds that only ever grow, whatever happens to the clock on the wall. */
fun uptime(): Long = start.elapsedNow().inWholeMilliseconds
