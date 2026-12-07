package dev.fieldnote.ui.enumerator

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fieldnote.engine.session.Outcome
import dev.fieldnote.ui.components.EmptyState
import dev.fieldnote.ui.components.ErrorState
import dev.fieldnote.ui.components.LoadingState
import dev.fieldnote.ui.components.PrimaryButton
import dev.fieldnote.ui.interview.InterviewScreen

/** An interview on the phone, with a close button that keeps the draft. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InterviewRoute(viewModel: InterviewViewModel, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { viewModel.pause() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.resume() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val title = (state as? InterviewUiState.Active)?.session?.survey?.title ?: "Interview"
                    Text(title, maxLines = 1)
                },
                navigationIcon = {
                    IconButton(onClick = {
                        viewModel.pause()
                        onClose()
                    }) {
                        val finished = state is InterviewUiState.Finished
                        Icon(
                            if (finished) Icons.AutoMirrored.Filled.ArrowBack else Icons.Filled.Close,
                            contentDescription = if (finished) "Back to home" else "Close and keep as draft",
                        )
                    }
                },
            )
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (val current = state) {
            InterviewUiState.Loading -> LoadingState("Opening the interview…", modifier)
            is InterviewUiState.Missing -> ErrorState("Interview not found", current.message, modifier)
            is InterviewUiState.Active -> InterviewScreen(current.session, viewModel::onAction, modifier)
            is InterviewUiState.Finished -> FinishedContent(current, onClose, modifier)
        }
    }
}

@Composable
private fun FinishedContent(state: InterviewUiState.Finished, onClose: () -> Unit, modifier: Modifier) {
    val (title, message) = when (state.outcome) {
        Outcome.Refused -> "Refusal recorded" to "Only the refusal was saved. Thank the respondent for their time."
        Outcome.Completed -> {
            val who = state.label.ifEmpty { "The interview" }
            val flags = if (state.flagCount > 0) " with ${state.flagCount} flag(s) for the researcher" else ""
            "Interview saved" to "$who is saved on this phone$flags. It will be sent at the next sync."
        }
    }
    EmptyState(
        if (state.outcome == Outcome.Completed) Icons.Filled.CheckCircle else Icons.Filled.Close,
        title,
        message,
        modifier,
    ) {
        PrimaryButton("Back to home", onClose, modifier = Modifier.fillMaxWidth(), icon = Icons.Filled.Home)
    }
}
