package dev.fieldnote.ui.researcher.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fieldnote.ui.components.Banner
import dev.fieldnote.ui.components.BannerTone
import dev.fieldnote.ui.components.FieldCard
import dev.fieldnote.ui.components.PrimaryButton
import dev.fieldnote.ui.components.QuietButton
import dev.fieldnote.ui.researcher.AiAssistant
import dev.fieldnote.ui.researcher.AiMode
import dev.fieldnote.ui.researcher.AiStatus
import dev.fieldnote.ui.researcher.CloudProvider
import dev.fieldnote.ui.researcher.HubHost
import dev.fieldnote.ui.researcher.PageHeader
import dev.fieldnote.ui.researcher.ServerStatus
import dev.fieldnote.ui.researcher.builder.NumberSetting
import dev.fieldnote.ui.researcher.builder.Picker
import dev.fieldnote.ui.theme.Spacing

/** Network address and AI settings. */
@Composable
internal fun SettingsScreen(host: HubHost, ai: AiAssistant) {
    Column(Modifier.fillMaxSize()) {
        PageHeader("Settings", "Network and AI. Fieldnote works fully offline; AI is optional.")
        Column(
            Modifier.widthIn(max = 840.dp).verticalScroll(rememberScrollState()).padding(Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.l),
        ) {
            NetworkCard(host)
            AiCard(ai)
        }
    }
}

@Composable
private fun NetworkCard(host: HubHost) {
    val server by host.server.collectAsStateWithLifecycle()
    FieldCard {
        Text("Network", style = MaterialTheme.typography.titleLarge)
        when (val current = server) {
            ServerStatus.Starting -> Text("Starting…")
            is ServerStatus.Failed -> Banner(current.message, BannerTone.Error)
            is ServerStatus.Running -> {
                Text("Port ${current.port}. Phones and browsers must be on the same Wi-Fi or hotspot as this laptop.")
                if (current.addresses.size > 1) {
                    Text(
                        "This laptop has several network addresses. Choose the one phones can reach:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Picker(
                        "Address",
                        current.address,
                        current.addresses,
                        { it ?: "None" },
                        { it?.let(host::chooseAddress) }
                    )
                } else {
                    Text("Address: ${current.address ?: "not connected to a network"}")
                }
                Text(
                    "Traffic on the local network is plain HTTP. Use a network you trust, such as the laptop's own hotspot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AiCard(ai: AiAssistant) {
    val status by ai.status.collectAsStateWithLifecycle()
    val settings by ai.settings.collectAsStateWithLifecycle()
    var mode by remember(settings) { mutableStateOf(settings.mode) }
    var provider by remember(settings) { mutableStateOf(settings.provider) }
    var timeout by remember(settings) { mutableStateOf(settings.timeoutSeconds) }
    var key by remember { mutableStateOf("") }
    FieldCard {
        Text("AI survey drafting", style = MaterialTheme.typography.titleLarge)
        when (val current = status) {
            AiStatus.Detecting -> Banner("Looking for a model…", BannerTone.Info)
            is AiStatus.Ready -> Banner("Ready: ${current.description}", BannerTone.Success)
            is AiStatus.Unavailable -> Banner(current.reason, BannerTone.Warning)
        }
        Text(
            "Local: install Ollama (ollama.com) and pull a model, for example “ollama pull llama3.2”. Nothing leaves this laptop. " +
                "Cloud: your own API key; the study description and survey are sent to the provider.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Picker("Mode", mode, AiMode.entries, { it.displayName }, { mode = it })
        Picker("Cloud provider", provider, CloudProvider.entries, { it.displayName }, { provider = it })
        OutlinedTextField(
            value = key,
            onValueChange = { key = it.trim() },
            label = { Text(if (settings.hasCloudKey) "API key (saved; type to replace)" else "API key") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            supportingText = { Text("Stored in the system keychain where available, never in the project or logs.") },
            modifier = Modifier.fillMaxWidth(),
        )
        NumberSetting(
            "Time limit per request (seconds)",
            timeout.toDouble(),
            "ai-timeout",
            { timeout = it?.toInt() ?: timeout }
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            PrimaryButton("Save", {
                ai.update(
                    settings.copy(
                        mode = mode,
                        provider = provider,
                        timeoutSeconds = timeout.coerceIn(MIN_TIMEOUT, MAX_TIMEOUT)
                    ),
                    key.ifEmpty { null }
                )
                key = ""
            }, icon = Icons.Filled.Check)
            QuietButton("Detect again", ai::refresh, icon = Icons.Filled.Refresh)
            if (settings.hasCloudKey) QuietButton("Forget saved key", { ai.update(settings, "") })
        }
    }
}

private const val MIN_TIMEOUT = 5
private const val MAX_TIMEOUT = 180
