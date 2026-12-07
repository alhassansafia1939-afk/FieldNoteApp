package dev.fieldnote.ui.researcher.team

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fieldnote.data.hub.Device
import dev.fieldnote.ui.components.Banner
import dev.fieldnote.ui.components.BannerTone
import dev.fieldnote.ui.components.EmptyState
import dev.fieldnote.ui.components.FieldCard
import dev.fieldnote.ui.components.QrCode
import dev.fieldnote.ui.components.QuietButton
import dev.fieldnote.ui.components.SectionTitle
import dev.fieldnote.ui.components.TimeFormat
import dev.fieldnote.ui.researcher.PageHeader
import dev.fieldnote.ui.researcher.ServerStatus
import dev.fieldnote.ui.researcher.builder.Picker
import dev.fieldnote.ui.theme.Spacing

/** Pair phones, manage devices and open a survey to respondents. */
@Composable
internal fun TeamScreen(viewModel: TeamViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        PageHeader(
            "Team",
            "Phones pair once over this laptop's Wi-Fi or hotspot. No internet or cloud account is needed."
        )
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.l)
        ) {
            ServerBanner(state.server)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.l)) {
                PairingCard(state, viewModel, Modifier.weight(1f))
                SelfFillCard(state, viewModel, Modifier.weight(1f))
            }
            SectionTitle("Paired phones (${state.devices.count { !it.revoked }})")
            if (state.devices.isEmpty()) {
                EmptyState(
                    Icons.Filled.Person,
                    "No phones paired yet",
                    "Scan the pairing QR code with the Fieldnote app on each enumerator's phone."
                )
            }
            state.devices.forEach { DeviceRow(it, viewModel) }
        }
    }
}

@Composable
private fun ServerBanner(server: ServerStatus) {
    when (server) {
        ServerStatus.Starting -> Banner("Starting the local server…", BannerTone.Info)
        is ServerStatus.Failed -> Banner("The local server could not start: ${server.message}", BannerTone.Error)
        is ServerStatus.Running -> if (server.address == null) {
            Banner(
                "This laptop is not on any Wi-Fi or hotspot. Connect to one (no internet needed), " +
                    "or turn on the laptop's hotspot, so phones can reach it.",
                BannerTone.Warning,
            )
        } else {
            Banner(
                "Listening at ${server.baseUrl}. If your system asks whether Fieldnote may accept incoming connections, choose Allow.",
                BannerTone.Success,
            )
        }
    }
}

@Composable
private fun PairingCard(state: TeamState, viewModel: TeamViewModel, modifier: Modifier) {
    FieldCard(modifier) {
        Text("Pair an enumerator's phone", style = MaterialTheme.typography.titleLarge)
        Text(
            "1. Connect the phone to this laptop's Wi-Fi or hotspot. 2. Open Fieldnote on the phone. 3. Scan this code. " +
                "Each code works once; a new one appears after every pairing.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val link = state.pairingLink
        if (link == null) {
            Text("The QR code appears once the laptop is on a network.", style = MaterialTheme.typography.bodyMedium)
        } else {
            QrCode(link.toString(), "Pairing QR code", Modifier.align(Alignment.CenterHorizontally))
            SelectionContainer {
                Text(link.toString(), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
            QuietButton("New code", viewModel::newPairingCode, icon = Icons.Filled.Refresh)
        }
    }
}

@Composable
private fun SelfFillCard(state: TeamState, viewModel: TeamViewModel, modifier: Modifier) {
    FieldCard(modifier) {
        Text("Open a survey to respondents", style = MaterialTheme.typography.titleLarge)
        Text(
            "Respondents with smartphones scan this code and fill in the survey in their browser. " +
                "Answers come straight to this laptop. They see validation errors but not the quality flags.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val published = state.publishedSurveys
        if (published.isEmpty()) {
            Text("Publish a survey first.", style = MaterialTheme.typography.bodyMedium)
            return@FieldCard
        }
        val open = published.firstOrNull { it.id == state.selfFillSurveyId }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Switch(
                checked = open != null,
                onCheckedChange = { checked -> viewModel.setSelfFill(if (checked) published.first().id else null) },
            )
            Text(if (open != null) "Open to respondents" else "Closed", style = MaterialTheme.typography.titleMedium)
        }
        if (open != null) {
            Picker("Survey", open, published, { it.title }, { viewModel.setSelfFill(it.id) })
            state.selfFillUrl?.let { url ->
                QrCode(url, "Self-fill QR code", Modifier.align(Alignment.CenterHorizontally))
                SelectionContainer {
                    Text(
                        url,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(device: Device, viewModel: TeamViewModel) {
    var confirm by remember { mutableStateOf(false) }
    FieldCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${device.enumeratorName} · ${device.deviceName}", style = MaterialTheme.typography.titleMedium)
                val sync = device.lastSyncAt?.let { "last sync ${TimeFormat.dateTime(it)}" } ?: "never synced"
                Text(
                    if (device.revoked) "Revoked" else "Paired ${TimeFormat.dateTime(device.pairedAt)} · $sync",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (device.revoked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!device.revoked) QuietButton("Revoke", { confirm = true }, icon = Icons.Filled.Delete)
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Revoke ${device.enumeratorName}'s phone?") },
            text = {
                Text(
                    "The phone can no longer sync. Interviews it already sent stay on this laptop. It can pair again with a new code."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    viewModel.revoke(device.id)
                }) { Text("Revoke") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}
