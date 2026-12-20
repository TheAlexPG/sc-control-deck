package app.controldeck.telemetry

import app.controldeck.model.LinkPhase
import com.squareup.wire.ProtoAdapter
import io.grpc.CallOptions
import io.grpc.ClientInterceptors
import io.grpc.ManagedChannel
import io.grpc.Metadata
import io.grpc.MethodDescriptor
import io.grpc.Status
import io.grpc.okhttp.OkHttpChannelBuilder
import io.grpc.stub.ClientCallStreamObserver
import io.grpc.stub.ClientCalls
import io.grpc.stub.ClientResponseObserver
import io.grpc.stub.MetadataUtils
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import sc.game.telemetry.v1.*

/**
 * Talks to the game's own telemetry service. On the tablet, 127.0.0.1:2942 is the PC's port of the
 * same number, carried over USB by `adb reverse`, so nothing is opened to the network.
 */
class GrpcGame(private val host: String = "127.0.0.1", private val port: Int = 2942) : GameService {
    private val grpc: ManagedChannel by lazy {
        OkHttpChannelBuilder.forAddress(host, port).usePlaintext().build()
    }

    private fun channel(passphrase: String) = ClientInterceptors.intercept(
        grpc,
        MetadataUtils.newAttachHeadersInterceptor(
            Metadata().apply {
                put(Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER), "Bearer $passphrase")
            },
        ),
    )

    override fun listen(secret: String): Flow<Signal> = callbackFlow {
        grpc.resetConnectBackoff()
        var call: ClientCallStreamObserver<TelemetryStreamRequest>? = null
        val observer = object : ClientResponseObserver<TelemetryStreamRequest, TelemetryStreamResponse> {
            override fun beforeStart(stream: ClientCallStreamObserver<TelemetryStreamRequest>) { call = stream }
            override fun onNext(frame: TelemetryStreamResponse) { trySend(Signal.Frame(frame)) }
            override fun onError(t: Throwable) { close(failure(t)) }
            override fun onCompleted() { close(LinkFailure(LinkPhase.GameNotReachable)) }
        }
        ClientCalls.asyncServerStreamingCall(
            channel(secret).newCall(STREAM, CallOptions.DEFAULT), TelemetryStreamRequest(), observer,
        )
        awaitClose { call?.cancel("screen closed", null) }
    }.buffer(Channel.UNLIMITED)

    override suspend fun actions(secret: String) = call(secret, ACTIONS, ListTriggerableActionsRequest())

    override suspend fun trigger(secret: String, request: TriggerGameActionRequest) = call(secret, TRIGGER, request)

    private suspend fun <Q, R> call(passphrase: String, method: MethodDescriptor<Q, R>, request: Q): R =
        withContext(Dispatchers.IO) {
            try {
                ClientCalls.blockingUnaryCall(
                    channel(passphrase), method, CallOptions.DEFAULT.withDeadlineAfter(3, TimeUnit.SECONDS), request,
                )
            } catch (e: Exception) {
                throw failure(e)
            }
        }

    private companion object {
        const val SERVICE = "sc.game.telemetry.v1.GameTelemetryService"
        val STREAM = method("TelemetryStream", MethodDescriptor.MethodType.SERVER_STREAMING,
            TelemetryStreamRequest.ADAPTER, TelemetryStreamResponse.ADAPTER)
        val ACTIONS = method("ListTriggerableActions", MethodDescriptor.MethodType.UNARY,
            ListTriggerableActionsRequest.ADAPTER, ListTriggerableActionsResponse.ADAPTER)
        val TRIGGER = method("TriggerGameAction", MethodDescriptor.MethodType.UNARY,
            TriggerGameActionRequest.ADAPTER, TriggerGameActionResponse.ADAPTER)

        fun failure(e: Throwable) =
            if (Status.fromThrowable(e).code == Status.Code.UNAUTHENTICATED) LinkFailure(LinkPhase.WrongPassphrase, refused = true)
            else LinkFailure(LinkPhase.GameNotReachable)

        fun <Q, R> method(name: String, type: MethodDescriptor.MethodType, request: ProtoAdapter<Q>, response: ProtoAdapter<R>) =
            MethodDescriptor.newBuilder(WireMarshaller(request), WireMarshaller(response))
                .setFullMethodName(MethodDescriptor.generateFullMethodName(SERVICE, name)).setType(type).build()
    }

    private class WireMarshaller<T>(private val adapter: ProtoAdapter<T>) : MethodDescriptor.Marshaller<T> {
        override fun stream(value: T): InputStream = adapter.encode(value).inputStream()
        override fun parse(stream: InputStream): T = stream.use { adapter.decode(it) }
    }
}
