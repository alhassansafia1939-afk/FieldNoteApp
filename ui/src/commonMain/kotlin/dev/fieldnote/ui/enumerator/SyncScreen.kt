package dev.fieldnote.ui.enumerator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fieldnote.data.sync.SyncProgress
import dev.fieldnote.ui.components.Banner
import dev.fieldnote.ui.components.BannerTone
import dev.fieldnote.ui.components.FieldCard
import dev.fieldnote.ui.components.PrimaryButton
import dev.fieldnote.ui.components.TimeFormat
import dev.fieldnote.ui.theme.Spacing

/** Sync: pending count, last sync time, a "Sync now" button and progress per batch. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SyncScreen(viewModel: SyncViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sync") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack
                    ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Spacing.m),
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                FieldCard {
                    Text(
                        "${state.pendingCount}",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text("interview version(s) waiting to be sent", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        state.lastSyncAt?.let { "Last sync: ${TimeFormat.dateTime(it)}" } ?: "Never synced",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.hubAddress.isNotEmpty()) {
                        Text(
                            "Laptop: ${state.hubAddress}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                ProgressSection(state.progress)
                PrimaryButton(
                    if (state.running) "Syncing…" else "Sync now",
                    viewModel::sync,
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.Refresh,
                    enabled = !state.running,
                )
                Text(
                    "Connect to the laptop's Wi-Fi or hotspot first. Sync can be interrupted safely: " +
                        "it continues where it stopped next time.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ProgressSection(progress: SyncProgress?) {
    when (progress) {
        null -> Unit
        SyncProgress.Connecting -> Step("Connecting to the laptop…", null)
        is SyncProgress.Uploading -> Step(
            "Sending interviews: ${progress.sent} of ${progress.total}",
            if (progress.total == 0) 1f else progress.sent.toFloat() / progress.total,
        )
        SyncProgress.DownloadingSurveys -> Step("Downloading the latest surveys…", null)
        is SyncProgress.Done -> {
            val surveys = "${progress.surveys} survey(s) up to date"
            Banner("Sync complete: ${progress.uploaded} interview(s) sent, $surveys.", BannerTone.Success)
            progress.rejected.forEach { Banner(it, BannerTone.Warning) }
        }
        is SyncProgress.Failed -> {
            val sent = if (progress.uploaded > 0) " ${progress.uploaded} interview(s) were sent before the error." else ""
            Banner(progress.error.message + sent, BannerTone.Error)
        }
    }
}

@Composable
private fun Step(text: String, fraction: Float?) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
        if (fraction == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
        }
    }
}
