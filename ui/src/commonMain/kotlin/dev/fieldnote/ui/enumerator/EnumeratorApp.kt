package dev.fieldnote.ui.enumerator

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.fieldnote.ui.components.LoadingState
import dev.fieldnote.ui.theme.FieldnoteTheme

/** Screens of the enumerator app. */
private sealed interface Route {
    data object Home : Route

    data class Interview(val draftId: String) : Route

    data object Sync : Route
}

/** The enumerator app: pairing first, then home, interviews and sync. */
@Composable
public fun EnumeratorApp(dependencies: EnumeratorDependencies) {
    FieldnoteTheme {
        Surface(Modifier.fillMaxSize()) {
            val pairingState = remember { dependencies.store.pairing }
            val pairing by pairingState.collectAsStateWithLifecycle(initialValue = LoadingMarker)
            when (pairing) {
                LoadingMarker -> LoadingState("Starting Fieldnote…")
                null -> PairScreen(
                    viewModel { PairViewModel(dependencies.syncer, dependencies.deviceName) },
                    dependencies.qrScanner,
                )
                else -> PairedApp(dependencies)
            }
        }
    }
}

/** Placeholder value while the pairing is read from storage. */
private val LoadingMarker = dev.fieldnote.data.enumerator.Pairing(
    "",
    "",
    "",
    "",
    "",
    kotlin.time.Instant.DISTANT_PAST,
    null
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PairedApp(dependencies: EnumeratorDependencies) {
    val stack = remember { mutableStateListOf<Route>(Route.Home) }
    val pop: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    BackHandler(enabled = stack.size > 1, onBack = pop)
    when (val route = stack.last()) {
        Route.Home -> HomeScreen(
            viewModel = viewModel { HomeViewModel(dependencies.store, dependencies.clock, dependencies.newId) },
            clock = dependencies.clock,
            onOpenInterview = { stack += Route.Interview(it) },
            onOpenSync = { stack += Route.Sync },
        )
        is Route.Interview -> InterviewRoute(
            viewModel = viewModel(key = "interview-${route.draftId}") {
                InterviewViewModel(route.draftId, dependencies.store, dependencies.clock, dependencies.newId)
            },
            onClose = pop,
        )
        Route.Sync -> SyncScreen(viewModel { SyncViewModel(dependencies.store, dependencies.syncer) }, onBack = pop)
    }
}
