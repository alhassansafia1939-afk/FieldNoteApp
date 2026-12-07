package dev.fieldnote.ui.researcher.builder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import dev.fieldnote.engine.design.SurveyEdits
import dev.fieldnote.engine.model.Choice
import dev.fieldnote.engine.model.Question
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.ui.components.QuietButton
import dev.fieldnote.ui.components.SecondaryButton
import dev.fieldnote.ui.components.SectionTitle
import dev.fieldnote.ui.theme.Spacing

private val idPattern = Regex("^[a-z][a-z0-9_]{0,63}$")

/** Edits one question: text, type, choices, range, skip logic and validation. */
@Composable
internal fun QuestionEditor(question: Question, survey: Survey, viewModel: BuilderViewModel) {
    val update: ((Question) -> Question) -> Unit = { transform -> viewModel.updateQuestion(question.id, transform) }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Text("Question", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (question.aiGenerated) {
                AiBadge()
                QuietButton("Accept", { update { it } }, icon = Icons.Filled.Check)
            }
            QuietButton("Delete question", { viewModel.removeQuestion(question.id) }, icon = Icons.Filled.Delete)
        }
        IdField(question, survey, viewModel)
        if (question.type != QuestionType.Consent) {
            Picker("Type", question.type, QuestionType.entries.filter { it != QuestionType.Consent }, { it.displayName }, { type ->
                update { current ->
                    current.copy(
                        type = type,
                        choices = if (type.isChoice) current.choices else emptyList()
                    )
                }
            })
        }
        TextSetting("Question text", question.label, { value -> update { it.copy(label = value) } }, minLines = 2)
        TextSetting(
            if (question.type == QuestionType.Consent) "Consent text read to the respondent" else "Hint (optional)",
            question.hint,
            { value -> update { it.copy(hint = value) } },
            minLines = 2,
        )
        if (question.type != QuestionType.Consent) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = question.required,
                    onCheckedChange = { checked -> update { it.copy(required = checked) } }
                )
                Text("An answer is required")
            }
        }
        if (question.type == QuestionType.SingleChoice || question.type == QuestionType.MultipleChoice) {
            ChoicesEditor(question, update)
        }
        if (question.type.isNumeric) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                NumberSetting(
                    "Minimum",
                    question.min,
                    "${question.id}-min",
                    { value -> update { it.copy(min = value) } },
                    Modifier.weight(1f)
                )
                NumberSetting(
                    "Maximum",
                    question.max,
                    "${question.id}-max",
                    { value -> update { it.copy(max = value) } },
                    Modifier.weight(1f)
                )
            }
        }
        if (question.type == QuestionType.SingleChoice) {
            TextSetting("Grid name (questions sharing a grid are checked for straight-lining)", question.grid.orEmpty(), { value ->
                update { it.copy(grid = value.trim().ifEmpty { null }) }
            })
        }
        if (question.type != QuestionType.Consent) {
            SectionTitle("Skip logic and validation")
            ExpressionField(
                "Show only if",
                question.relevantIf.orEmpty(),
                survey,
                { value -> update { it.copy(relevantIf = value.ifBlank { null }) } },
                placeholder = "owns_phone == \"yes\"",
            )
            ExpressionField(
                "Constraint (use . for this answer)",
                question.constraint.orEmpty(),
                survey,
                { value -> update { it.copy(constraint = value.ifBlank { null }) } },
                allowSelf = true,
                placeholder = ". <= household_size",
            )
            if (!question.constraint.isNullOrBlank()) {
                TextSetting("Message when the constraint fails", question.constraintMessage.orEmpty(), { value ->
                    update { it.copy(constraintMessage = value.ifBlank { null }) }
                })
            }
        }
    }
}

@Composable
private fun IdField(question: Question, survey: Survey, viewModel: BuilderViewModel) {
    var text by remember(question.id) { mutableStateOf(question.id) }
    val problem = when {
        text == question.id -> null
        !idPattern.matches(text) -> "Use lower-case letters, digits and _, starting with a letter"
        survey.question(text) != null -> "Another question already uses this id"
        else -> null
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.trim() },
            label = { Text("Variable name (CSV column)") },
            isError = problem != null,
            supportingText = { Text(problem ?: "Renaming also updates skip logic and rules that use it") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        SecondaryButton(
            "Rename",
            { viewModel.renameQuestion(question.id, text) },
            enabled = text != question.id && problem == null
        )
    }
}

@Composable
private fun ChoicesEditor(question: Question, update: ((Question) -> Question) -> Unit) {
    SectionTitle("Choices")
    val choices = question.choices
    fun replace(index: Int, choice: Choice) = update {
        it.copy(
            choices = it.choices.toMutableList().apply { set(index, choice) }
        )
    }
    choices.forEachIndexed { index, choice ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            OutlinedTextField(
                value = choice.code,
                onValueChange = { replace(index, choice.copy(code = it.trim())) },
                label = { Text("Code") },
                singleLine = true,
                isError = choice.code.isBlank() || choices.count { it.code == choice.code } > 1,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = choice.label,
                onValueChange = { replace(index, choice.copy(label = it)) },
                label = { Text("Label") },
                singleLine = true,
                modifier = Modifier.weight(2f),
            )
            IconButton(onClick = { update { it.copy(choices = it.choices.moved(index, -1)) } }, enabled = index > 0) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move choice up")
            }
            IconButton(
                onClick = { update { it.copy(choices = it.choices.moved(index, 1)) } },
                enabled = index < choices.lastIndex
            ) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move choice down")
            }
            IconButton(onClick = { update { it.copy(choices = it.choices.filterIndexed { i, _ -> i != index }) } }) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete choice")
            }
        }
    }
    QuietButton("Add choice", {
        update {
            val code = SurveyEdits.uniqueId(it.choices.map { choice -> choice.code }, "option")
            it.copy(choices = it.choices + Choice(code, "Option ${it.choices.size + 1}"))
        }
    }, icon = Icons.Filled.Add)
}

private fun <T> List<T>.moved(index: Int, delta: Int): List<T> {
    val target = index + delta
    if (target !in indices) return this
    return toMutableList().apply { add(target, removeAt(index)) }
}
