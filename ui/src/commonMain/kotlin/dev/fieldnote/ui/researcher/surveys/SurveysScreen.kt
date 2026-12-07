package dev.fieldnote.ui.researcher.surveys

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fieldnote.data.hub.HubSurveySummary
import dev.fieldnote.engine.templates.SurveyTemplate
import dev.fieldnote.ui.components.Banner
import dev.fieldnote.ui.components.BannerTone
import dev.fieldnote.ui.components.EmptyState
import dev.fieldnote.ui.components.FieldCard
import dev.fieldnote.ui.components.LoadingState
import dev.fieldnote.ui.components.PrimaryButton
import dev.fieldnote.ui.components.QuietButton
import dev.fieldnote.ui.components.SecondaryButton
import dev.fieldnote.ui.components.SectionTitle
import dev.fieldnote.ui.components.TimeFormat
import dev.fieldnote.ui.researcher.AiStatus
import dev.fieldnote.ui.researcher.PageHeader
import dev.fieldnote.ui.theme.Spacing

/** The researcher's surveys, with the ways to create a new one. */
@Composable
internal fun SurveysScreen(
    viewModel: SurveysViewModel,
    onOpenBuilder: (String) -> Unit,
    onOpenDashboard: (String) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<HubSurveySummary?>(null) }
    Column(Modifier.fillMaxSize()) {
        PageHeader("Surveys", "Design a survey, publish it, and phones download it at their next sync.")
        if (state.loading) {
            LoadingState("Loading surveys…")
            return@Column
        }
        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            state.message?.let { message ->
                item { Banner(message, BannerTone.Info) { QuietButton("Dismiss", viewModel::dismissMessage) } }
            }
            item { NewSurveyPanel(state, viewModel, onOpenBuilder) }
            item { SectionTitle("Your surveys") }
            if (state.surveys.isEmpty()) {
                item {
                    EmptyState(
                        Icons.AutoMirrored.Filled.List,
                        "No surveys yet",
                        "Start from a template above, or describe your study and let AI draft one.",
                    )
                }
            }
            items(state.surveys, key = { it.id }) { survey ->
                SurveyRow(
                    survey = survey,
                    onEdit = { onOpenBuilder(survey.id) },
                    onDashboard = { onOpenDashboard(survey.id) },
                    onPublish = { viewModel.publish(survey.id) },
                    onDelete = { deleting = survey },
                )
            }
        }
    }
    deleting?.let { survey ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete “${survey.title}”?") },
            text = {
                Text(
                    "The survey and every response collected with it are deleted from this laptop. Export first if you need the data."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    viewModel.delete(survey.id)
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun NewSurveyPanel(state: SurveysState, viewModel: SurveysViewModel, onOpenBuilder: (String) -> Unit) {
    var description by remember { mutableStateOf("") }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
        FieldCard(Modifier.weight(1f)) {
            Text("Start from a template", style = MaterialTheme.typography.titleMedium)
            SurveyTemplate.entries.forEach { template ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(template.title, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            template.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    QuietButton(
                        "Use",
                        { viewModel.createFromTemplate(template, onOpenBuilder) },
                        icon = Icons.Filled.Add
                    )
                }
            }
            QuietButton("Blank survey", { viewModel.createBlank(onOpenBuilder) }, icon = Icons.Filled.Add)
        }
        FieldCard(Modifier.weight(1f)) {
            Text("Describe your study", style = MaterialTheme.typography.titleMedium)
            Text(
                aiCaption(state.ai),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                placeholder = {
                    Text(
                        "e.g. A survey of 200 smallholder farmers about irrigation, crop yields and access to credit"
                    )
                },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
                enabled = state.ai is AiStatus.Ready && state.drafting != DraftingState.Working,
            )
            when (val drafting = state.drafting) {
                DraftingState.Working -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s)
                ) {
                    CircularProgressIndicator(Modifier.width(24.dp))
                    Text("Drafting… this can take up to the time limit set in Settings.", Modifier.weight(1f))
                    QuietButton("Cancel", viewModel::cancelDraft)
                }
                is DraftingState.Failed -> Banner(drafting.message, BannerTone.Warning) {
                    QuietButton("Dismiss", viewModel::dismissDraftError)
                }
                DraftingState.Idle -> PrimaryButton(
                    "Draft with AI",
                    { viewModel.draftWithAi(description, onOpenBuilder) },
                    icon = Icons.Filled.Star,
                    enabled = state.ai is AiStatus.Ready && description.isNotBlank(),
                )
            }
        }
    }
}

private fun aiCaption(status: AiStatus): String = when (status) {
    AiStatus.Detecting -> "Looking for an AI model…"
    is AiStatus.Ready -> "Uses ${status.description}. You review and edit everything before publishing."
    is AiStatus.Unavailable -> "AI is not available: ${status.reason}"
}

@Composable
private fun SurveyRow(
    survey: HubSurveySummary,
    onEdit: () -> Unit,
    onDashboard: () -> Unit,
    onPublish: () -> Unit,
    onDelete: () -> Unit,
) {
    FieldCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(survey.title, style = MaterialTheme.typography.titleLarge)
                val status = survey.publishedVersion?.let { "Published, version $it" } ?: "Draft, not published yet"
                Text(
                    "$status · edited ${TimeFormat.dateTime(survey.updatedAt)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                modifier = Modifier.padding(start = Spacing.m)
            ) {
                SecondaryButton("Edit", onEdit, icon = Icons.Filled.Edit)
                SecondaryButton("Publish", onPublish, icon = Icons.AutoMirrored.Filled.Send)
                SecondaryButton("Dashboard", onDashboard, icon = Icons.Filled.Home)
                QuietButton("Delete", onDelete, icon = Icons.Filled.Delete)
            }
        }
    }
}
