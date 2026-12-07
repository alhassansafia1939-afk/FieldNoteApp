package dev.fieldnote.ui.researcher.builder

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import dev.fieldnote.engine.model.Question
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Section
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.ui.components.QuietButton
import dev.fieldnote.ui.theme.Spacing

/** The survey's structure: details, sections with their questions, and the quality rules. */
@Composable
internal fun OutlinePane(
    survey: Survey,
    selection: Selection,
    viewModel: BuilderViewModel,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier.fillMaxHeight(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = Spacing.s)
    ) {
        item {
            OutlineRow(
                "Survey details and settings",
                Selection.Details == selection,
                icon = { Icon(Icons.Filled.Settings, null) }
            ) {
                viewModel.select(Selection.Details)
            }
        }
        survey.sections.forEach { section ->
            item(key = "section-${section.id}") { SectionHeaderRow(section, selection, viewModel) }
            items(section.questions, key = { "q-${it.id}" }) { question -> QuestionRow(question, selection, viewModel) }
            item(key = "add-${section.id}") { AddQuestionButton(section, viewModel) }
        }
        item {
            QuietButton(
                "Add section",
                viewModel::addSection,
                icon = Icons.Filled.Add,
                modifier = Modifier.padding(horizontal = Spacing.s)
            )
        }
        item {
            OutlineRow(
                "Quality rules (${survey.qualityRules.size})",
                selection == Selection.Rules,
                icon = { Icon(Icons.Filled.Warning, null) },
            ) { viewModel.select(Selection.Rules) }
        }
    }
}

@Composable
private fun SectionHeaderRow(section: Section, selection: Selection, viewModel: BuilderViewModel) {
    OutlineRow(
        section.title.ifBlank { "Untitled section" },
        selection == Selection.SectionItem(section.id),
        emphasis = true,
        detail = section.relevantIf?.let { "Shown if $it" },
    ) { viewModel.select(Selection.SectionItem(section.id)) }
}

@Composable
private fun QuestionRow(question: Question, selection: Selection, viewModel: BuilderViewModel) {
    val selected = selection == Selection.QuestionItem(question.id)
    OutlineRow(
        question.label.ifBlank { "(no text)" },
        selected,
        detail = "${question.id} · ${question.type.displayName}" + if (question.relevantIf != null) " · conditional" else "",
        indent = true,
        badge = if (question.aiGenerated) ({ AiBadge() }) else null,
        trailing = if (selected) {
            {
                Row {
                    IconButton(onClick = { viewModel.moveQuestion(question.id, -1) }) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up")
                    }
                    IconButton(onClick = { viewModel.moveQuestion(question.id, 1) }) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down")
                    }
                }
            }
        } else {
            null
        },
    ) { viewModel.select(Selection.QuestionItem(question.id)) }
}

@Composable
private fun AddQuestionButton(section: Section, viewModel: BuilderViewModel) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(start = Spacing.l)) {
        QuietButton("Add question", { open = true }, icon = Icons.Filled.Add)
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            QuestionType.entries.filter { it != QuestionType.Consent }.forEach { type ->
                DropdownMenuItem(text = { Text(type.displayName) }, onClick = {
                    open = false
                    viewModel.addQuestion(section.id, type)
                })
            }
        }
    }
}

@Composable
private fun OutlineRow(
    title: String,
    selected: Boolean,
    emphasis: Boolean = false,
    detail: String? = null,
    indent: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
    badge: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) colors.secondaryContainer else colors.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(
                start = if (indent) Spacing.l else Spacing.m,
                end = Spacing.s,
                top = Spacing.s,
                bottom = Spacing.s
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        icon?.invoke()
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = if (emphasis) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            detail?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            badge?.invoke()
        }
        trailing?.invoke()
    }
}
