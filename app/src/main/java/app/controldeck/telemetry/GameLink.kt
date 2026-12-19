package app.controldeck.telemetry

import app.controldeck.model.DeckAction
import app.controldeck.model.DeckState
import app.controldeck.model.LinkPhase
import app.controldeck.model.PressResult
import io.grpc.ManagedChannel
import io.grpc.Metadata
import io.grpc.Status
import io.grpc.okhttp.OkHttpChannelBuilder
import io.grpc.stub.ClientCallStreamObserver
import io.grpc.stub.ClientResponseObserver
import io.grpc.stub.MetadataUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sc.game.telemetry.v1.Api
import sc.game.telemetry.v1.GameTelemetryServiceGrpc
import java.util.concurrent.TimeUnit

/**
 * Talks to the game's own telemetry service. On the tablet, 127.0.0.1:2942 is the PC's port of the
 * same number, carried over USB by `adb reverse`, so nothing is opened to the network.
 */
class GameLink(
    private val host: String = "127.0.0.1",
    private val port: Int = 2942,
    private val staleAfterMillis: Long = 2_000,
    private val retryMillis: Long = 1_500,
) {
    private val grpc: ManagedChannel by lazy {
        OkHttpChannelBuilder.forAddress(host, port).usePlaintext().build()
    }

    private fun headers(passphrase: String) = MetadataUtils.newAttachHeadersInterceptor(
        Metadata().apply {
            put(Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER), "Bearer $passphrase")
        },
    )

    /**
     * Emits the newest state, reconnecting until the collector leaves or the passphrase is refused.
     * Equal states are emitted too: alarms and boarding count time by the frames that arrive.
     */
    fun stream(passphrase: String): Flow<DeckState> = channelFlow {
        if (passphrase.isBlank()) {
            send(DeckState(link = LinkPhase.NeedsPassphrase))
            return@channelFlow
        }
        send(DeckState(link = LinkPhase.Connecting))
        while (true) {
            grpc.resetConnectBackoff()
            var last = DeckState()
            var lastFrameAt = System.nanoTime()
            var refused = false
            val watchdog = launch {
                while (true) {
                    delay(250)
                    val silent = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - lastFrameAt)
                    if (last.link == LinkPhase.Live && silent > staleAfterMillis) {
                        last = last.copy(link = LinkPhase.Stale)
                        send(last)
                    }
                }
            }
            frames(passphrase)
                .catch { e ->
                    val code = Status.fromThrowable(e).code
                    refused = code == Status.Code.UNAUTHENTICATED
                    val phase = if (refused) LinkPhase.WrongPassphrase else LinkPhase.GameNotReachable
                    send(DeckState(link = phase))
                }
                .collect {
                    lastFrameAt = System.nanoTime()
                    last = it
                    send(it)
                }
            watchdog.cancel()
            // Wrong guesses are rate limited by the game, so wait for the player to change it.
            if (refused) return@channelFlow
            delay(retryMillis)
        }
    }.buffer(Channel.CONFLATED)

    /** One stream. A repeated sequence number means the game froze, so it does not count as a frame. */
    private fun frames(passphrase: String): Flow<DeckState> = callbackFlow {
        val mapper = FrameMapper()
        var sequence = -1L
        var call: ClientCallStreamObserver<Api.TelemetryStreamRequest>? = null
        val observer = object : ClientResponseObserver<Api.TelemetryStreamRequest, Api.TelemetryStreamResponse> {
            override fun beforeStart(stream: ClientCallStreamObserver<Api.TelemetryStreamRequest>) { call = stream }
            override fun onNext(frame: Api.TelemetryStreamResponse) {
                val state = mapper.map(frame)
                if (frame.header.sequence != sequence) {
                    sequence = frame.header.sequence
                    trySend(state)
                }
            }
            override fun onError(t: Throwable) { close(t) }
            override fun onCompleted() { close(Status.UNAVAILABLE.asRuntimeException()) }
        }
        GameTelemetryServiceGrpc.newStub(grpc).withInterceptors(headers(passphrase))
            .telemetryStream(Api.TelemetryStreamRequest.getDefaultInstance(), observer)
        awaitClose { call?.cancel("screen closed", null) }
    }.buffer(Channel.CONFLATED)

    suspend fun actions(passphrase: String): List<DeckAction> = withContext(Dispatchers.IO) {
        blocking(passphrase).listTriggerableActions(Api.ListTriggerableActionsRequest.getDefaultInstance())
            .actionsList.map { DeckAction(it.actionName, it.category, it.holdable) }
    }

    /** Call this only from a button the player pressed. RSI's terms forbid automated actions. */
    suspend fun trigger(passphrase: String, id: String, holdMillis: Int?): PressResult = withContext(Dispatchers.IO) {
        try {
            val request = Api.TriggerGameActionRequest.newBuilder().setActionName(id)
                .apply { if (holdMillis != null) setHoldMs(holdMillis) }.build()
            describe(blocking(passphrase).triggerGameAction(request).status)
        } catch (e: Exception) {
            if (Status.fromThrowable(e).code == Status.Code.UNAUTHENTICATED) PressResult.WrongPassphrase else PressResult.NoConnection
        }
    }

    private fun blocking(passphrase: String) = GameTelemetryServiceGrpc.newBlockingStub(grpc)
        .withInterceptors(headers(passphrase)).withDeadlineAfter(3, TimeUnit.SECONDS)

    companion object {
        fun describe(status: Api.TriggerGameActionStatus) = when (status) {
            Api.TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_OK -> PressResult.Done
            Api.TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_UNKNOWN_ACTION -> PressResult.UnknownAction
            Api.TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_MAP_INACTIVE -> PressResult.NotAvailable
            Api.TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_RATE_LIMITED -> PressResult.TooFast
            Api.TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_HOLD_NOT_ALLOWED -> PressResult.HoldNotAllowed
            Api.TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_FILTERED -> PressResult.Blocked
            else -> PressResult.Failed
        }
    }
}
