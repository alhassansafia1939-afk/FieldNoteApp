package dev.fieldnote.ui.interview

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.session.AnswerFormatter
import dev.fieldnote.engine.session.ReviewIssue
import dev.fieldnote.engine.session.SessionMode
import dev.fieldnote.engine.session.SurveySession
import dev.fieldnote.ui.components.Banner
import dev.fieldnote.ui.components.BannerTone
import dev.fieldnote.ui.components.PrimaryButton
import dev.fieldnote.ui.components.SecondaryButton
import dev.fieldnote.ui.theme.Spacing

/** The last screen: anything left to fix, a summary of the answers, and Finish. */
@Composable
internal fun ReviewContent(session: SurveySession, onAction: (InterviewAction) -> Unit) {
    val issues = session.reviewIssues
    val selfFill = session.mode == SessionMode.SelfFill
    Text(
        if (issues.isEmpty()) "Ready to finish" else "Almost done",
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.semantics { heading() },
    )
    if (issues.isEmpty()) {
        Text(
            if (selfFill) "Check your answers below, then submit." else "Check the answers with the respondent, then finish.",
            style = MaterialTheme.typography.bodyLarge,
        )
    } else {
        Banner("${issues.size} item(s) need attention before finishing. Tap one to fix it.", BannerTone.Warning)
        issues.forEach { issue -> IssueRow(issue, session, onAction) }
    }
    PrimaryButton(
        if (selfFill) "Submit" else "Finish interview",
        { onAction(InterviewAction.Complete) },
        modifier = Modifier.fillMaxWidth(),
        icon = if (selfFill) Icons.AutoMirrored.Filled.Send else Icons.Filled.CheckCircle,
        enabled = session.canComplete,
    )
    SecondaryButton(
        "Back",
        { onAction(InterviewAction.Back) },
        modifier = Modifier.fillMaxWidth(),
        icon = Icons.AutoMirrored.Filled.ArrowBack,
        enabled = session.canGoBack,
    )
    Text("Your answers", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Spacing.m))
    session.relevantQuestions.filter { it.type != QuestionType.Consent }.forEach { question ->
        val answer = AnswerFormatter.display(question, session.answerOf(question.id)).ifEmpty { "No answer" }
        AnswerRow(question.label, answer) { onAction(InterviewAction.GoTo(question.id)) }
    }
}

@Composable
private fun IssueRow(issue: ReviewIssue, session: SurveySession, onAction: (InterviewAction) -> Unit) {
    val text = when (issue) {
        is ReviewIssue.Unanswered -> "${session.survey.question(issue.questionId)?.label.orEmpty()}: ${issue.message}"
        is ReviewIssue.UnresolvedFlag -> issue.flag.message
    }
    val target = issue.questionId
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().let { base ->
            if (target != null) base.clickable(role = Role.Button) { onAction(InterviewAction.GoTo(target)) } else base
        },
    ) {
        Row(
            Modifier.padding(Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s)
        ) {
            Icon(Icons.Filled.Edit, contentDescription = null)
            Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun AnswerRow(label: String, answer: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = Spacing.s)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(answer, style = MaterialTheme.typography.bodyLarge)
    }
    HorizontalDivider()
}
