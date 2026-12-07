package dev.fieldnote.ui.enumerator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fieldnote.ui.components.Banner
import dev.fieldnote.ui.components.BannerTone
import dev.fieldnote.ui.components.PrimaryButton
import dev.fieldnote.ui.components.SecondaryButton
import dev.fieldnote.ui.theme.Spacing

/** First screen on a new phone: enter your name and scan the laptop's pairing QR code. */
@Composable
internal fun PairScreen(viewModel: PairViewModel, qrScanner: QrScanner?) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var scanning by remember { mutableStateOf(false) }
    if (scanning && qrScanner != null) {
        qrScanner({ link ->
            scanning = false
            viewModel.onScanned(link)
        }, { scanning = false })
        return
    }
    Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Text(
                "Welcome to Fieldnote",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                "Pair this phone with the researcher's laptop once. After that you can work offline for days " +
                    "and sync whenever you are back on the laptop's Wi-Fi.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Steps()
            OutlinedTextField(
                value = state.name,
                onValueChange = viewModel::onNameChange,
                label = { Text("Your name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )
            if (qrScanner != null) {
                PrimaryButton(
                    "Scan pairing QR code",
                    { scanning = true },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.Search,
                    enabled = !state.busy,
                )
                Text("Or type the link shown under the QR code:", style = MaterialTheme.typography.bodyMedium)
            }
            OutlinedTextField(
                value = state.link,
                onValueChange = viewModel::onLinkChange,
                label = { Text("Pairing link") },
                placeholder = { Text("http://192.168.1.20:8080/pair?token=…") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            state.error?.let { Banner(it, BannerTone.Error) }
            SecondaryButton(
                if (state.busy) "Pairing…" else "Pair with laptop",
                viewModel::pair,
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.Check,
                enabled = state.canPair,
            )
        }
    }
}

@Composable
private fun Steps() {
    val steps = listOf(
        "Connect this phone to the same Wi-Fi or hotspot as the laptop.",
        "On the laptop, open Team and show the pairing QR code.",
        "Enter your name, then scan the code.",
    )
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        steps.forEachIndexed { index, step ->
            Text(
                "${index + 1}. $step",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
