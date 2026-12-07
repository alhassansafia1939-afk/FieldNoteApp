package dev.fieldnote.ui.researcher.builder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.fieldnote.engine.design.SurveyValidator
import dev.fieldnote.engine.model.QualityRule
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Section
import dev.fieldnote.engine.model.Severity
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.ui.components.FieldCard
import dev.fieldnote.ui.components.QuietButton
import dev.fieldnote.ui.components.SecondaryButton
import dev.fieldnote.ui.components.SectionTitle
import dev.fieldnote.ui.theme.Spacing

/** Edits the survey's title, description and survey-wide quality settings. */
@Composable
internal fun DetailsEditor(survey: Survey, issues: List<SurveyValidator.Issue>, viewModel: BuilderViewModel) {
    val settings = survey.settings
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Text("Survey details", style = MaterialTheme.typography.titleLarge)
        TextSetting("Title", survey.title, { viewModel.updateDetails(title = it) })
        TextSetting("Description (shown to enumerators)", survey.description, {
            viewModel.updateDetails(description = it)
        }, minLines = 2)
        SectionTitle("Built-in quality checks")
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            NumberSetting(
                "Minimum interview length (seconds)",
                settings.minDurationSeconds.toDouble(),
                "min-duration",
                { viewModel.updateDetails(settings = settings.copy(minDurationSeconds = it?.toInt() ?: 0)) },
                Modifier.weight(1f),
            )
            NumberSetting(
                "Straight-lining: minimum grid size",
                settings.straightLiningMinItems.toDouble(),
                "straight-lining",
                { viewModel.updateDetails(settings = settings.copy(straightLiningMinItems = it?.toInt() ?: 0)) },
                Modifier.weight(1f),
            )
            NumberSetting(
                "Target number of responses",
                settings.targetResponses.toDouble(),
                "target",
                { viewModel.updateDetails(settings = settings.copy(targetResponses = it?.toInt() ?: 0)) },
                Modifier.weight(1f),
            )
        }
        val candidates = listOf<String?>(null) + survey.questions
            .filter { it.type == QuestionType.ShortText || it.type == QuestionType.Integer }
            .map { it.id }
        Picker(
            "Respondent ID question (duplicate check)",
            settings.respondentIdQuestion,
            candidates,
            { it ?: "None" },
            { viewModel.updateDetails(settings = settings.copy(respondentIdQuestion = it)) },
        )
        IssuesList(issues)
    }
}

@Composable
private fun IssuesList(issues: List<SurveyValidator.Issue>) {
    SectionTitle(if (issues.isEmpty()) "No problems found" else "Problems (${issues.size})")
    issues.forEach { issue ->
        Text(
            "${if (issue.isError) "Error" else "Check"} · ${issue.location}: ${issue.message}",
            style = MaterialTheme.typography.bodyMedium,
            color = if (issue.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Edits a section's title and skip condition. */
@Composable
internal fun SectionEditor(section: Section, survey: Survey, viewModel: BuilderViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Section", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            QuietButton(
                "Delete section and its questions",
                { viewModel.removeSection(section.id) },
                icon = Icons.Filled.Delete
            )
        }
        TextSetting("Title", section.title, { viewModel.renameSection(section.id, it) })
        ExpressionField(
            "Show this whole section only if",
            section.relevantIf.orEmpty(),
            survey,
            { viewModel.setSectionRelevance(section.id, it) },
            placeholder = "age >= 18",
        )
        Text(
            "${section.questions.size} question(s). Add questions from the outline on the left.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Edits the quality rules: conditions that flag contradictions during the interview. */
@Composable
internal fun RulesEditor(survey: Survey, state: BuilderState, viewModel: BuilderViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Text("Quality rules", style = MaterialTheme.typography.titleLarge)
        Text(
            "A rule flags the interview when its condition is true, for example age < 18 && marital_status == \"married_20y\". " +
                "The enumerator must correct an answer or confirm it with a note. Use {question_id} in the message to show answers.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), verticalAlignment = Alignment.CenterVertically) {
            SecondaryButton("Add rule", viewModel::addRule, icon = Icons.Filled.Add)
            if (state.suggesting) {
                CircularProgressIndicator()
                Text("Asking the AI for rules…")
            } else {
                SecondaryButton(
                    "Suggest rules with AI",
                    viewModel::suggestRules,
                    icon = Icons.Filled.Star,
                    enabled = state.aiAvailable
                )
            }
        }
        if (survey.qualityRules.isEmpty()) {
            Text(
                "No rules yet. Fieldnote still checks speed, duplicate respondent IDs and straight-lining automatically."
            )
        }
        survey.qualityRules.forEach { rule -> RuleCard(rule, survey, viewModel) }
    }
}

@Composable
private fun RuleCard(rule: QualityRule, survey: Survey, viewModel: BuilderViewModel) {
    val update: ((QualityRule) -> QualityRule) -> Unit = { viewModel.updateRule(rule.id, it) }
    FieldCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text(rule.id, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (rule.aiGenerated) {
                AiBadge()
                QuietButton("Accept", { update { it } }, icon = Icons.Filled.Check)
            }
            QuietButton("Delete", { viewModel.removeRule(rule.id) }, icon = Icons.Filled.Delete)
        }
        ExpressionField("Flag when", rule.condition, survey, { value -> update { it.copy(condition = value) } })
        TextSetting("Message for the enumerator", rule.message, { value -> update { it.copy(message = value) } })
        Picker("Severity", rule.severity, Severity.entries, { if (it == Severity.Error) "Error" else "Warning" }, { value ->
            update { it.copy(severity = value) }
        })
    }
}
