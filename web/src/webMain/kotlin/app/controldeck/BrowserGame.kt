package app.controldeck

import app.controldeck.model.LinkPhase
import app.controldeck.telemetry.GameService
import app.controldeck.telemetry.LinkFailure
import app.controldeck.telemetry.Signal
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js
import kotlinx.browser.window
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withTimeoutOrNull
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.toByteArray
import org.khronos.webgl.toInt8Array
import org.w3c.dom.ARRAYBUFFER
import org.w3c.dom.BinaryType
import org.w3c.dom.WebSocket
import sc.game.telemetry.v1.*

/**
 * Reaches the game through Control Deck Link, which passes the game's own messages on unchanged.
 * The first byte of a binary message says what it is: 0x10 a frame, 0x11 an answer, 0x01 and 0x02 a request.
 */
class BrowserGame : GameService {
    private var socket: WebSocket? = null
    private val waiting = mutableMapOf<Int, CompletableDeferred<ByteArray>>()
    private var lastRequest = 0

    override fun listen(secret: String): Flow<Signal> = callbackFlow {
        val address = (if (window.location.protocol == "https:") "wss://" else "ws://") + window.location.host + "/link"
        val link = WebSocket(address)
        link.binaryType = BinaryType.ARRAYBUFFER
        link.onopen = { link.send("key $secret") }
        link.onmessage = { event ->
            val data = event.data
            if (isText(data)) when (textOf(data)) {
                "ok" -> socket = link
                "refused" -> close(LinkFailure(LinkPhase.KeyRefused, refused = true))
                "game connecting" -> trySend(Signal.NoGame(LinkPhase.Connecting))
                "game unreachable" -> trySend(Signal.NoGame(LinkPhase.GameNotReachable))
                "game wrong-passphrase" -> trySend(Signal.NoGame(LinkPhase.WrongPassphrase))
                "game no-passphrase" -> trySend(Signal.NoGame(LinkPhase.NeedsPassphrase))
            } else {
                val bytes = (data as ArrayBuffer).bytes()
                if (bytes.isNotEmpty()) when (bytes[0]) {
                    FRAME -> trySend(Signal.Frame(TelemetryStreamResponse.ADAPTER.decode(bytes.copyOfRange(1, bytes.size))))
                    ANSWER -> answered(bytes)
                }
            }
        }
        link.onclose = { close(LinkFailure(LinkPhase.PcNotReachable)) }
        awaitClose {
            if (socket === link) {
                socket = null
                waiting.values.forEach { it.completeExceptionally(LinkFailure(LinkPhase.PcNotReachable)) }
                waiting.clear()
            }
            link.onclose = null
            link.close()
        }
    }.buffer(Channel.UNLIMITED)

    override suspend fun actions(secret: String) =
        ListTriggerableActionsResponse.ADAPTER.decode(ask(LIST, ByteArray(0)))

    override suspend fun trigger(secret: String, request: TriggerGameActionRequest) =
        TriggerGameActionResponse.ADAPTER.decode(ask(TRIGGER, request.encode()))

    private suspend fun ask(kind: Byte, request: ByteArray): ByteArray {
        val link = socket ?: throw LinkFailure(LinkPhase.PcNotReachable)
        val id = ++lastRequest
        val answer = CompletableDeferred<ByteArray>()
        waiting[id] = answer
        val head = byteArrayOf(kind, (id shr 24).toByte(), (id shr 16).toByte(), (id shr 8).toByte(), id.toByte())
        link.send((head + request).toInt8Array())
        return withTimeoutOrNull(4_000) { answer.await() }
            ?: throw LinkFailure(LinkPhase.PcNotReachable).also { waiting.remove(id) }
    }

    private fun answered(bytes: ByteArray) {
        val answer = waiting.remove(bytes.int(1)) ?: return
        if (bytes[5] == 0.toByte()) answer.complete(bytes.copyOfRange(6, bytes.size))
        else answer.completeExceptionally(LinkFailure(LinkPhase.GameNotReachable))
    }

    private fun ByteArray.int(at: Int) = (0..3).fold(0) { sum, i -> (sum shl 8) or (this[at + i].toInt() and 0xff) }

    private companion object {
        const val LIST: Byte = 0x01
        const val TRIGGER: Byte = 0x02
        const val FRAME: Byte = 0x10
        const val ANSWER: Byte = 0x11
    }
}

internal fun ArrayBuffer.bytes(): ByteArray = Int8Array(this).toByteArray()

@OptIn(ExperimentalWasmJsInterop::class)
private fun isText(data: JsAny?): Boolean = js("typeof data === 'string'")

@OptIn(ExperimentalWasmJsInterop::class)
private fun textOf(data: JsAny?): String = js("data")
