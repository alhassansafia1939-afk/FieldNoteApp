package dev.fieldnote.ui.researcher.builder

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fieldnote.engine.session.Position
import dev.fieldnote.ui.components.Banner
import dev.fieldnote.ui.components.BannerTone
import dev.fieldnote.ui.components.EmptyState
import dev.fieldnote.ui.components.ErrorState
import dev.fieldnote.ui.components.LoadingState
import dev.fieldnote.ui.components.PrimaryButton
import dev.fieldnote.ui.components.QuietButton
import dev.fieldnote.ui.components.StatusChip
import dev.fieldnote.ui.interview.InterviewScreen
import dev.fieldnote.ui.theme.Density
import dev.fieldnote.ui.theme.FieldnoteTheme
import dev.fieldnote.ui.theme.Spacing

/** The survey builder: outline, editor and a live preview running the phones' interview. */
@Composable
internal fun BuilderScreen(viewModel: BuilderViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val survey = state.survey
    when {
        state.missing -> ErrorState("Survey not found", "It may have been deleted.", onRetry = onBack)
        survey == null -> LoadingState("Opening the survey…")
        else -> Column(Modifier.fillMaxSize()) {
            BuilderTopBar(state, viewModel, onBack)
            state.message?.let { message ->
                Banner(
                    message,
                    BannerTone.Info,
                    Modifier.padding(Spacing.s)
                ) { QuietButton("Dismiss", viewModel::dismissMessage) }
            }
            Row(Modifier.fillMaxSize()) {
                OutlinePane(survey, state.selection, viewModel, Modifier.width(300.dp))
                VerticalDivider()
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(Spacing.l)) {
                        when (val selection = state.selection) {
                            Selection.Details -> DetailsEditor(survey, state.issues, viewModel)
                            Selection.Rules -> RulesEditor(survey, state, viewModel)
                            is Selection.SectionItem -> survey.sections.firstOrNull { it.id == selection.id }
                                ?.let { SectionEditor(it, survey, viewModel) }
                            is Selection.QuestionItem -> survey.question(
                                selection.id
                            )?.let { QuestionEditor(it, survey, viewModel) }
                        }
                    }
                }
                VerticalDivider()
                PreviewPane(state, viewModel, Modifier.width(400.dp))
            }
        }
    }
}

@Composable
private fun BuilderTopBar(state: BuilderState, viewModel: BuilderViewModel, onBack: () -> Unit) {
    val survey = state.survey ?: return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.s, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        IconButton(
            onClick = onBack
        ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to surveys") }
        Column(Modifier.weight(1f)) {
            Text(survey.title, style = MaterialTheme.typography.titleLarge)
            Text(
                if (state.saved) "All changes saved · version ${survey.version}" else "Saving…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.hasAiItems) {
            QuietButton("Accept all AI items", viewModel::acceptAiItems, icon = Icons.Filled.Check)
        }
        val status = FieldnoteTheme.status
        if (state.errorCount > 0) {
            StatusChip(
                "${state.errorCount} error(s)",
                Icons.Filled.Warning,
                MaterialTheme.colorScheme.errorContainer,
                MaterialTheme.colorScheme.onErrorContainer
            )
        } else {
            StatusChip("Ready to publish", Icons.Filled.CheckCircle, status.successContainer, status.onSuccessContainer)
        }
        PrimaryButton(
            "Publish",
            viewModel::publish,
            icon = Icons.AutoMirrored.Filled.Send,
            enabled = state.errorCount == 0
        )
    }
    HorizontalDivider()
}

@Composable
private fun PreviewPane(state: BuilderState, viewModel: BuilderViewModel, modifier: Modifier) {
    Column(modifier.fillMaxHeight().padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Live preview", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Exactly what enumerators see",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            QuietButton("Restart", viewModel::restartPreview, icon = Icons.Filled.Refresh)
        }
        val preview = state.preview
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.fillMaxSize().border(
                6.dp,
                MaterialTheme.colorScheme.outlineVariant,
                MaterialTheme.shapes.extraLarge
            ),
        ) {
            FieldnoteTheme(density = Density.Field) {
                Surface(Modifier.fillMaxSize().padding(6.dp)) {
                    when {
                        preview == null -> LoadingState("Starting preview…")
                        preview.position is Position.Finished -> EmptyState(
                            Icons.Filled.CheckCircle,
                            "Preview finished",
                            "Nothing was saved: previews never create responses.",
                        ) { PrimaryButton("Restart preview", viewModel::restartPreview, icon = Icons.Filled.Refresh) }
                        else -> InterviewScreen(preview, viewModel::onPreviewAction)
                    }
                }
            }
        }
    }
}
