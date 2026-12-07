package dev.fieldnote.desktop

import dev.fieldnote.data.hub.HubStore
import dev.fieldnote.engine.export.CsvExport
import dev.fieldnote.server.HubServer
import dev.fieldnote.server.LanAddresses
import dev.fieldnote.ui.researcher.ExportResult
import dev.fieldnote.ui.researcher.HubHost
import dev.fieldnote.ui.researcher.ServerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * The desktop side of [HubHost]: runs the embedded server, watches the LAN addresses (they change
 * when the researcher switches Wi-Fi or turns on a hotspot) and writes exports to disk.
 */
internal class DesktopHubHost(
    private val hubServer: HubServer,
    private val store: HubStore,
    private val scope: CoroutineScope,
) : HubHost {
    private val status = MutableStateFlow<ServerStatus>(ServerStatus.Starting)
    private var port = 0

    override val server: StateFlow<ServerStatus> = status.asStateFlow()

    /** Starts the server and keeps the address list fresh. */
    fun start() {
        scope.launch(Dispatchers.IO) {
            port = try {
                hubServer.start()
            } catch (exception: IOException) {
                status.value = ServerStatus.Failed(exception.message ?: "No free port")
                return@launch
            }
            while (isActive) {
                refreshAddresses()
                delay(ADDRESS_REFRESH_MILLIS)
            }
        }
    }

    override fun chooseAddress(address: String) {
        scope.launch {
            store.writeSetting(HubStore.PREFERRED_ADDRESS, address)
            refreshAddresses()
        }
    }

    override suspend fun export(name: String, export: CsvExport): ExportResult = withContext(Dispatchers.IO) {
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm"))
        val safeName = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "survey" }
        val folder = File(AppDirectories.exports, "${safeName}_$stamp")
        try {
            folder.mkdirs()
            val files = mapOf("data.csv" to export.data, "codebook.csv" to export.codebook, "flags.csv" to export.flags)
            files.forEach { (file, content) -> File(folder, file).writeText(content, Charsets.UTF_8) }
            ExportResult.Saved(folder.absolutePath, files.keys.toList())
        } catch (exception: IOException) {
            ExportResult.Failed(exception.message ?: "Could not write to ${folder.absolutePath}")
        }
    }

    override fun openFolder(path: String) {
        val folder = File(path)
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            scope.launch(Dispatchers.IO) { Desktop.getDesktop().open(folder) }
        }
    }

    private suspend fun refreshAddresses() {
        val addresses = LanAddresses.detect().map { it.ip }.distinct()
        val preferred = store.readSetting(HubStore.PREFERRED_ADDRESS)
        val chosen = preferred?.takeIf { it in addresses } ?: addresses.firstOrNull()
        val next = ServerStatus.Running(chosen, addresses, port)
        if (status.value != next) status.value = next
    }

    private companion object {
        const val ADDRESS_REFRESH_MILLIS = 5_000L
    }
}
