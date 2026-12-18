package com.clarklevis.dsh.desktop.platform

import com.clarklevis.dsh.shared.platform.GatewayClock
import com.clarklevis.dsh.shared.platform.GatewayConnectionSpec
import com.clarklevis.dsh.shared.platform.GatewayNetworkMonitor
import com.clarklevis.dsh.shared.platform.GatewayNetworkState
import com.clarklevis.dsh.shared.platform.GatewayTransport
import com.clarklevis.dsh.shared.platform.GatewayTransportEvent
import com.clarklevis.dsh.shared.platform.GatewayTransportFrame
import com.clarklevis.dsh.shared.platform.GatewayTransportState
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * 桌面端 WebSocket 传输：与 Android OkHttpGatewayTransport 相同的握手头、代次隔离、
 * 有序事件队列与失败映射，交给共享层 SplitGatewayTransport / GatewayRuntime 使用。
 */
class DesktopGatewayTransport(
    private val deviceName: String
) : GatewayTransport {
    private val activeGeneration = AtomicLong()
    private val mutableState = MutableStateFlow<GatewayTransportState>(GatewayTransportState.Closed())
    private val eventChannel = Channel<GatewayTransportEvent>(Channel.UNLIMITED)
    private val lock = Any()
    private var socket: WebSocket? = null

    override val state: StateFlow<GatewayTransportState> = mutableState.asStateFlow()
    override val events: Flow<GatewayTransportEvent> = eventChannel.receiveAsFlow()

    override suspend fun open(spec: GatewayConnectionSpec) {
        activeGeneration.set(spec.generation)
        synchronized(lock) {
            socket?.cancel()
            socket = null
        }
        publishState(GatewayTransportState.Opening(spec.generation))
        val builder = Request.Builder()
            .url(spec.endpoint)
            .header(DEVICE_ID_HEADER, spec.deviceId)
            .header(DEVICE_NAME_HEADER, Base64.getEncoder().encodeToString(deviceName.toByteArray(Charsets.UTF_8)))
            .header(
                "Sec-WebSocket-Protocol",
                spec.pairingCode?.let { "$MOBILE_PROTOCOL, $PAIR_PROTOCOL_PREFIX$it" } ?: MOBILE_PROTOCOL
            )
        spec.channel?.let { builder.header("X-DSH-Channel", it) }
        spec.bearerToken?.takeIf(String::isNotBlank)?.let { builder.header("Authorization", "Bearer $it") }
        val listener = Listener(spec.generation)
        val client = defaultClient()
        synchronized(lock) {
            socket = client.newWebSocket(builder.build(), listener)
        }
    }

    override suspend fun send(text: String) {
        val active = synchronized(lock) { socket } ?: throw IllegalStateException("not-connected")
        check(active.send(text)) { "send-queue-closed" }
    }

    override suspend fun close() {
        val closedGeneration = activeGeneration.getAndSet(0)
        val active = synchronized(lock) {
            val value = socket
            socket = null
            value
        }
        runCatching { active?.close(NORMAL_CLOSURE, null) }
        publishState(GatewayTransportState.Closed(closedGeneration))
    }

    private inner class Listener(private val listenerGeneration: Long) : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (!isCurrent(listenerGeneration, webSocket)) return
            publishState(GatewayTransportState.Open(listenerGeneration))
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (!isCurrent(listenerGeneration, webSocket)) return
            val bytes = utf8ByteCount(text)
            if (bytes > MAXIMUM_INCOMING_MESSAGE_SIZE) {
                failIncoming(webSocket, "incoming-message-too-large", MESSAGE_TOO_BIG)
            } else {
                acceptMessage(webSocket, text, bytes)
            }
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            if (!isCurrent(listenerGeneration, webSocket)) return
            if (bytes.size > MAXIMUM_INCOMING_MESSAGE_SIZE) {
                failIncoming(webSocket, "incoming-message-too-large", MESSAGE_TOO_BIG)
                return
            }
            acceptMessage(webSocket, bytes.utf8(), bytes.size)
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            if (!isCurrent(listenerGeneration, webSocket)) return
            runCatching { webSocket.close(if (code == NO_STATUS_CODE) NORMAL_CLOSURE else code, null) }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (!isCurrent(listenerGeneration, webSocket)) return
            synchronized(lock) { if (socket === webSocket) socket = null }
            publishState(
                GatewayTransportState.Failed(
                    generation = listenerGeneration,
                    closeCode = code,
                    reason = when (code) {
                        AUTHENTICATION_REQUIRED -> "authentication-required"
                        POLICY_VIOLATION -> "policy-violation"
                        else -> "websocket-failure"
                    },
                    recoverable = code !in setOf(AUTHENTICATION_REQUIRED, POLICY_VIOLATION)
                )
            )
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (!isCurrent(listenerGeneration, webSocket)) return
            synchronized(lock) { if (socket === webSocket) socket = null }
            publishState(
                GatewayTransportState.Failed(
                    generation = listenerGeneration,
                    httpStatus = response?.code,
                    reason = "websocket-failure",
                    recoverable = response?.code != HTTP_UNAUTHORIZED
                )
            )
        }

        private fun acceptMessage(webSocket: WebSocket, text: String, byteCount: Int) {
            if (!isCurrent(listenerGeneration, webSocket)) return
            if (byteCount > MAXIMUM_INCOMING_MESSAGE_SIZE) {
                failIncoming(webSocket, "incoming-message-too-large", MESSAGE_TOO_BIG)
                return
            }
            eventChannel.trySend(
                GatewayTransportEvent.Frame(GatewayTransportFrame(listenerGeneration, text, byteCount))
            )
        }

        private fun failIncoming(webSocket: WebSocket, reasonCode: String, closeCode: Int) {
            if (!isCurrent(listenerGeneration, webSocket)) return
            synchronized(lock) { if (socket === webSocket) socket = null }
            activeGeneration.compareAndSet(listenerGeneration, 0)
            runCatching { webSocket.close(closeCode, reasonCode) }
            publishState(
                GatewayTransportState.Failed(
                    generation = listenerGeneration,
                    closeCode = closeCode,
                    reason = reasonCode,
                    recoverable = true
                )
            )
        }
    }

    private fun isCurrent(candidateGeneration: Long, candidateSocket: WebSocket): Boolean =
        candidateGeneration == activeGeneration.get() && synchronized(lock) { socket === candidateSocket }

    private fun publishState(state: GatewayTransportState) {
        mutableState.value = state
        eventChannel.trySend(GatewayTransportEvent.State(state))
    }

    private fun utf8ByteCount(text: String): Int {
        var count = 0
        for (char in text) {
            count += when {
                char.code <= 0x7f -> 1
                char.code <= 0x7ff -> 2
                else -> 3
            }
            if (count > MAXIMUM_INCOMING_MESSAGE_SIZE) return count
        }
        return count
    }

    companion object {
        private const val DEVICE_ID_HEADER = "X-DSH-Device-ID"
        private const val DEVICE_NAME_HEADER = "X-DSH-Device-Name"
        private const val MOBILE_PROTOCOL = "dsh-mobile-v1"
        private const val PAIR_PROTOCOL_PREFIX = "dsh-pair."
        private const val MAXIMUM_INCOMING_MESSAGE_SIZE = 64 * 1024 * 1024
        private const val NORMAL_CLOSURE = 1000
        private const val NO_STATUS_CODE = 1005
        private const val POLICY_VIOLATION = 1008
        private const val MESSAGE_TOO_BIG = 1009
        private const val AUTHENTICATION_REQUIRED = 4003
        private const val HTTP_UNAUTHORIZED = 401

        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .pingInterval(30, TimeUnit.SECONDS)
                .connectTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()
        }

        fun defaultClient(): OkHttpClient = sharedClient
    }
}

object DesktopClock : GatewayClock {
    override fun nowEpochMilliseconds(): Long = System.currentTimeMillis()
    override suspend fun delay(milliseconds: Long) {
        kotlinx.coroutines.delay(milliseconds)
    }
}

object DesktopNetworkMonitor : GatewayNetworkMonitor {
    override val state: StateFlow<GatewayNetworkState> = MutableStateFlow(GatewayNetworkState.AVAILABLE)
}
