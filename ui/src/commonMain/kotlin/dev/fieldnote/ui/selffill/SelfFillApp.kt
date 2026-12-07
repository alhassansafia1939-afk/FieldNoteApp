package dev.fieldnote.ui.selffill

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.fieldnote.engine.session.Outcome
import dev.fieldnote.ui.components.EmptyState
import dev.fieldnote.ui.components.ErrorState
import dev.fieldnote.ui.components.LoadingState
import dev.fieldnote.ui.components.PrimaryButton
import dev.fieldnote.ui.interview.InterviewScreen
import dev.fieldnote.ui.theme.FieldnoteTheme
import dev.fieldnote.ui.theme.Spacing

/** The respondent's self-fill page, served by the laptop to phones on its Wi-Fi. */
@Composable
public fun SelfFillApp(dependencies: SelfFillDependencies) {
    FieldnoteTheme(darkTheme = false) {
        Surface(Modifier.fillMaxSize()) {
            val viewModel = viewModel { SelfFillViewModel(dependencies) }
            val state by viewModel.state.collectAsStateWithLifecycle()
            when (val current = state) {
                SelfFillState.Loading -> LoadingState("Loading the survey…")
                SelfFillState.Submitting -> LoadingState("Sending your answers…")
                SelfFillState.Closed -> EmptyState(
                    Icons.Filled.Info,
                    "This survey is not open right now",
                    "Ask the researcher to open it, then reload this page.",
                ) { PrimaryButton("Reload", viewModel::load, icon = Icons.Filled.Refresh) }
                is SelfFillState.Unavailable -> ErrorState(
                    "Could not reach the survey",
                    "Make sure you are connected to the researcher's Wi-Fi. ${current.message}",
                    onRetry = viewModel::load,
                )
                is SelfFillState.SubmitFailed -> ErrorState(
                    "Your answers are not sent yet",
                    "They are saved in this browser. ${current.message}",
                    onRetry = viewModel::retrySubmit,
                )
                is SelfFillState.Submitted -> ThankYou(current.outcome)
                is SelfFillState.Filling -> Column(Modifier.fillMaxSize()) {
                    Text(
                        current.session.survey.title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.s),
                    )
                    InterviewScreen(current.session, viewModel::onAction, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ThankYou(outcome: Outcome) {
    EmptyState(
        Icons.Filled.CheckCircle,
        "Thank you!",
        if (outcome == Outcome.Completed) {
            "Your answers were sent to the researcher. You can close this page."
        } else {
            "You chose not to take part. Nothing else was recorded. You can close this page."
        },
    )
}
