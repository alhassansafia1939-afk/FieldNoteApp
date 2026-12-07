package dev.fieldnote.server

import dev.fieldnote.data.hub.HubService
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.netty.NettyApplicationEngine
import java.io.IOException
import java.net.BindException
import java.net.InetSocketAddress
import java.net.ServerSocket

/**
 * The embedded HTTP server the laptop runs for phones and browsers. It listens on all interfaces
 * so devices on the Wi-Fi or hotspot can reach it.
 */
public class HubServer(private val hub: HubService) {
    private var server: EmbeddedServer<NettyApplicationEngine, NettyApplicationEngine.Configuration>? = null

    /** The port the server listens on, once started. */
    public var port: Int = 0
        private set

    /**
     * Starts on [preferredPort], or the next free port within [PORT_ATTEMPTS].
     *
     * @throws IOException when no port in the range is free.
     */
    public fun start(preferredPort: Int = DEFAULT_PORT): Int {
        val chosen = (preferredPort until preferredPort + PORT_ATTEMPTS).firstOrNull(::isFree)
            ?: throw IOException("Ports $preferredPort to ${preferredPort + PORT_ATTEMPTS - 1} are all in use")
        val started = embeddedServer(Netty, port = chosen, host = "0.0.0.0") { fieldnoteModule(hub) }
        started.start(wait = false)
        server = started
        port = chosen
        return chosen
    }

    /** Stops the server. */
    public fun stop() {
        server?.stop(gracePeriodMillis = STOP_GRACE_MILLIS, timeoutMillis = STOP_TIMEOUT_MILLIS)
        server = null
    }

    private fun isFree(port: Int): Boolean = try {
        ServerSocket().use { socket ->
            socket.reuseAddress = false
            socket.bind(InetSocketAddress("0.0.0.0", port))
        }
        true
    } catch (_: BindException) {
        false
    }

    public companion object {
        /** Port tried first. */
        public const val DEFAULT_PORT: Int = 8080

        private const val PORT_ATTEMPTS = 20
        private const val STOP_GRACE_MILLIS = 500L
        private const val STOP_TIMEOUT_MILLIS = 2_000L
    }
}
