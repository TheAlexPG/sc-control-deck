package app.controldeck.telemetry

import app.controldeck.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import sc.game.telemetry.v1.ListTriggerableActionsResponse
import sc.game.telemetry.v1.TelemetryStreamResponse
import sc.game.telemetry.v1.TriggerGameActionRequest
import sc.game.telemetry.v1.TriggerGameActionResponse
import sc.game.telemetry.v1.TriggerGameActionStatus
import kotlin.time.TimeSource

/**
 * The three calls of the game's telemetry service. The tablet app makes them over the USB cable, the
 * browser asks Control Deck Link to make them. [secret] is the game's passphrase on the tablet and the
 * access key of Control Deck Link in the browser. A call that fails throws [LinkFailure].
 */
interface GameService {
    fun listen(secret: String): Flow<Signal>
    suspend fun actions(secret: String): ListTriggerableActionsResponse
    suspend fun trigger(secret: String, request: TriggerGameActionRequest): TriggerGameActionResponse
}

sealed interface Signal {
    class Frame(val data: TelemetryStreamResponse) : Signal
    /** The way to the game is open, but the game itself is not there (yet). */
    class NoGame(val phase: LinkPhase) : Signal
}

/** [refused] means that trying again with the same secret is pointless. */
class LinkFailure(val phase: LinkPhase, val refused: Boolean = false) : Exception(phase.name)

class GameLink(
    private val game: GameService,
    private val staleAfterMillis: Long = 2_000,
    private val retryMillis: Long = 1_500,
) {
    /**
     * Emits the newest state, reconnecting until the collector leaves or the secret is refused.
     * Equal states are emitted too: alarms and boarding count time by the frames that arrive.
     */
    fun stream(secret: String): Flow<DeckState> = channelFlow {
        if (secret.isBlank()) {
            send(DeckState(link = LinkPhase.NeedsPassphrase))
            return@channelFlow
        }
        send(DeckState(link = LinkPhase.Connecting))
        while (true) {
            var last = DeckState()
            var lastFrame = TimeSource.Monotonic.markNow()
            var refused = false
            val watchdog = launch {
                while (true) {
                    delay(250)
                    if (last.link == LinkPhase.Live && lastFrame.elapsedNow().inWholeMilliseconds > staleAfterMillis) {
                        last = last.copy(link = LinkPhase.Stale)
                        send(last)
                    }
                }
            }
            states(secret)
                .catch { e ->
                    refused = (e as? LinkFailure)?.refused == true
                    send(DeckState(link = (e as? LinkFailure)?.phase ?: LinkPhase.GameNotReachable))
                }
                .collect {
                    lastFrame = TimeSource.Monotonic.markNow()
                    last = it
                    send(it)
                }
            watchdog.cancel()
            // Wrong guesses are rate limited, so wait for the player to change it.
            if (refused) return@channelFlow
            delay(retryMillis)
        }
    }.buffer(Channel.CONFLATED)

    /**
     * One stream. Every frame goes through the mapper, but a repeated sequence number means the game
     * froze, so it does not count as a frame.
     */
    private fun states(secret: String): Flow<DeckState> = flow {
        var mapper = FrameMapper()
        var sequence = -1L
        game.listen(secret).collect { signal ->
            when (signal) {
                is Signal.Frame -> {
                    val state = mapper.map(signal.data)
                    val number = signal.data.header_?.sequence ?: 0L
                    if (number != sequence) {
                        sequence = number
                        emit(state)
                    }
                }
                is Signal.NoGame -> {
                    mapper = FrameMapper()
                    sequence = -1L
                    emit(DeckState(link = signal.phase))
                }
            }
        }
    }.flowOn(Dispatchers.Default).buffer(Channel.CONFLATED)

    suspend fun actions(secret: String): List<DeckAction> =
        game.actions(secret).actions.map { DeckAction(it.action_name, it.category, it.holdable) }

    /** Call this only from a button the player pressed. RSI's terms forbid automated actions. */
    suspend fun trigger(secret: String, id: String, holdMillis: Int?): PressResult = try {
        describe(game.trigger(secret, TriggerGameActionRequest(action_name = id, hold_ms = holdMillis)).status)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if ((e as? LinkFailure)?.refused == true) PressResult.WrongPassphrase else PressResult.NoConnection
    }

    companion object {
        fun describe(status: TriggerGameActionStatus) = when (status) {
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_OK -> PressResult.Done
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_UNKNOWN_ACTION -> PressResult.UnknownAction
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_MAP_INACTIVE -> PressResult.NotAvailable
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_RATE_LIMITED -> PressResult.TooFast
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_HOLD_NOT_ALLOWED -> PressResult.HoldNotAllowed
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_FILTERED -> PressResult.Blocked
            else -> PressResult.Failed
        }
    }
}
