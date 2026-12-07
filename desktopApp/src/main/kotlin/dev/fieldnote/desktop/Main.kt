package dev.fieldnote.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.fieldnote.data.JvmDatabases
import dev.fieldnote.data.hub.HubService
import dev.fieldnote.data.hub.HubStore
import dev.fieldnote.server.HubServer
import dev.fieldnote.ui.researcher.ResearcherApp
import dev.fieldnote.ui.researcher.ResearcherDependencies
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.io.File
import java.net.InetAddress
import kotlin.time.Clock

/** The researcher's desktop app: the composition root that wires every component together. */
fun main() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val clock = Clock.System
    val store = HubStore(JvmDatabases.hub(File(AppDirectories.data, "fieldnote.db")), Dispatchers.IO, clock)
    val service = HubService(store, hubName = "Fieldnote on ${hostName()}")
    val server = HubServer(service)
    val host = DesktopHubHost(server, store, scope).apply { start() }
    val ai = KoogAiAssistant(store, SecretStore(), scope).apply { refresh() }
    val dependencies = ResearcherDependencies(store, service, host, ai, clock)

    application {
        Window(
            onCloseRequest = {
                server.stop()
                scope.cancel()
                exitApplication()
            },
            title = "Fieldnote",
            state = rememberWindowState(size = DpSize(1440.dp, 920.dp)),
        ) {
            ResearcherApp(dependencies, darkTheme = isSystemInDarkTheme())
        }
    }
}

private fun hostName(): String = runCatching {
    InetAddress.getLocalHost().hostName.substringBefore(
        '.'
    )
}.getOrDefault("this laptop")
