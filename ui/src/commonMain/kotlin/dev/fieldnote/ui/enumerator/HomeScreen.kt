package dev.fieldnote.ui.enumerator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fieldnote.data.enumerator.Draft
import dev.fieldnote.data.enumerator.InterviewSummary
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.session.Outcome
import dev.fieldnote.ui.components.EmptyState
import dev.fieldnote.ui.components.FieldCard
import dev.fieldnote.ui.components.LoadingState
import dev.fieldnote.ui.components.PrimaryButton
import dev.fieldnote.ui.components.QuietButton
import dev.fieldnote.ui.components.SecondaryButton
import dev.fieldnote.ui.components.SectionTitle
import dev.fieldnote.ui.components.StatusChip
import dev.fieldnote.ui.components.TimeFormat
import dev.fieldnote.ui.theme.FieldnoteTheme
import dev.fieldnote.ui.theme.Spacing
import kotlin.time.Clock

/** The enumerator's home screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreen(
    viewModel: HomeViewModel,
    clock: Clock,
    onOpenInterview: (String) -> Unit,
    onOpenSync: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var menuOpen by remember { mutableStateOf(false) }
    var confirmUnpair by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Fieldnote")
                        state.pairing?.let {
                            Text(
                                "${it.enumeratorName} · paired with ${it.hubName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { menuOpen = true }
                    ) { Icon(Icons.Filled.MoreVert, contentDescription = "More options") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Unpair from laptop") }, onClick = {
                            menuOpen = false
                            confirmUnpair = true
                        })
                    }
                },
            )
        },
    ) { padding ->
        if (state.loading) {
            LoadingState("Opening your interviews…", Modifier.padding(padding))
        } else {
            HomeContent(state, viewModel, clock, onOpenInterview, onOpenSync, Modifier.padding(padding))
        }
    }
    if (confirmUnpair) {
        AlertDialog(
            onDismissRequest = { confirmUnpair = false },
            title = { Text("Unpair this phone?") },
            text = {
                Text(
                    if (state.pendingCount > 0) {
                        "${state.pendingCount} interview(s) are not synced yet. They stay on this phone and will sync after you pair again."
                    } else {
                        "Your interviews stay on this phone. You can pair again at any time."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmUnpair = false
                    viewModel.unpair()
                }) { Text("Unpair") }
            },
            dismissButton = { TextButton(onClick = { confirmUnpair = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun HomeContent(
    state: HomeState,
    viewModel: HomeViewModel,
    clock: Clock,
    onOpenInterview: (String) -> Unit,
    onOpenSync: () -> Unit,
    modifier: Modifier,
) {
    var editing by remember { mutableStateOf<InterviewSummary?>(null) }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s + Spacing.xs),
        ) {
            item { SyncCard(state, clock, onOpenSync) }
            item { SectionTitle("Surveys") }
            if (state.surveys.isEmpty()) {
                item {
                    EmptyState(
                        Icons.AutoMirrored.Filled.List,
                        "No surveys yet",
                        "Sync with the laptop to download the surveys the researcher has published.",
                        Modifier.fillMaxWidth().padding(vertical = Spacing.m),
                    )
                }
            }
            items(state.surveys, key = { "survey-${it.id}" }) { survey ->
                SurveyCard(survey) { viewModel.startInterview(survey, onOpenInterview) }
            }
            if (state.drafts.isNotEmpty()) {
                item { SectionTitle("In progress") }
                items(state.drafts, key = { "draft-${it.id}" }) { draft ->
                    DraftRow(draft, state.surveyTitle(draft.surveyId), clock, onOpenInterview, viewModel::deleteDraft)
                }
            }
            if (state.waiting.isNotEmpty()) {
                item { SectionTitle("Waiting to sync (${state.waiting.size})") }
                items(
                    state.waiting,
                    key = { "w-${it.id}" }
                ) { InterviewRow(it, state.surveyTitle(it.surveyId)) { editing = it } }
            }
            if (state.synced.isNotEmpty()) {
                item { SectionTitle("On the laptop (${state.synced.size})") }
                items(
                    state.synced,
                    key = { "s-${it.id}" }
                ) { InterviewRow(it, state.surveyTitle(it.surveyId)) { editing = it } }
            }
        }
    }
    editing?.let { summary ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit this interview?") },
            text = { Text("Your changes are saved as a new version. The original stays on record.") },
            confirmButton = {
                TextButton(onClick = {
                    editing = null
                    viewModel.editInterview(summary.id, onOpenInterview)
                }) { Text("Edit") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SyncCard(state: HomeState, clock: Clock, onOpenSync: () -> Unit) {
    FieldCard {
        val pending = state.pendingCount
        Text(
            if (pending == 0L) "Everything is synced" else "$pending interview(s) waiting to sync",
            style = MaterialTheme.typography.titleMedium,
        )
        val lastSync = state.pairing?.lastSyncAt
        Text(
            lastSync?.let { "Last sync ${TimeFormat.relative(it, clock.now())}" } ?: "Not synced yet",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "You can keep interviewing offline. Sync when you are back on the laptop's Wi-Fi.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SecondaryButton("Sync with laptop", onOpenSync, modifier = Modifier.fillMaxWidth(), icon = Icons.Filled.Refresh)
    }
}

@Composable
private fun SurveyCard(survey: Survey, onStart: () -> Unit) {
    FieldCard {
        Text(survey.title, style = MaterialTheme.typography.titleLarge)
        if (survey.description.isNotBlank()) {
            Text(
                survey.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            "${survey.questions.size} questions · version ${survey.version}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PrimaryButton("Start interview", onStart, modifier = Modifier.fillMaxWidth(), icon = Icons.Filled.PlayArrow)
    }
}

@Composable
private fun DraftRow(
    draft: Draft,
    surveyTitle: String,
    clock: Clock,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }
    FieldCard {
        Text(draft.label.ifEmpty { "New interview" }, style = MaterialTheme.typography.titleMedium)
        Text(
            "$surveyTitle · saved ${TimeFormat.relative(draft.updatedAt, clock.now())}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            PrimaryButton("Resume", { onOpen(draft.id) }, icon = Icons.Filled.PlayArrow)
            QuietButton("Discard", { confirmDelete = true }, icon = Icons.Filled.Delete)
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Discard this draft?") },
            text = { Text("The answers collected so far will be deleted from this phone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete(draft.id)
                }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } },
        )
    }
}

@Composable
private fun InterviewRow(summary: InterviewSummary, surveyTitle: String, onEdit: () -> Unit) {
    FieldCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                val title = when {
                    summary.outcome == Outcome.Refused -> "Declined consent"
                    summary.label.isNotEmpty() -> summary.label
                    else -> "Interview"
                }
                Text(title, style = MaterialTheme.typography.titleMedium)
                val version = if (summary.revision > 1) " · version ${summary.revision}" else ""
                Text(
                    "$surveyTitle · ${TimeFormat.dateTime(summary.completedAt)}$version",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    if (summary.syncedAt != null) {
                        StatusChip(
                            "On laptop",
                            Icons.Filled.CheckCircle,
                            FieldnoteTheme.status.successContainer,
                            FieldnoteTheme.status.onSuccessContainer,
                        )
                    } else {
                        StatusChip(
                            "Not synced",
                            Icons.Filled.Refresh,
                            MaterialTheme.colorScheme.secondaryContainer,
                            MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    if (summary.flagCount > 0) {
                        StatusChip(
                            "${summary.flagCount} flag(s)",
                            Icons.Filled.Warning,
                            FieldnoteTheme.status.warningContainer,
                            FieldnoteTheme.status.onWarningContainer,
                        )
                    }
                }
            }
            if (summary.outcome == Outcome.Completed) {
                IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit interview") }
            }
        }
    }
}
