package dev.fieldnote.ui.interview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.fieldnote.engine.model.Question
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.session.Position
import dev.fieldnote.engine.session.SurveySession
import dev.fieldnote.ui.components.PrimaryButton
import dev.fieldnote.ui.components.SecondaryButton
import dev.fieldnote.ui.theme.FieldnoteTheme
import dev.fieldnote.ui.theme.Spacing

/**
 * The interview: one question per screen, a progress bar, inline validation and flags, and
 * Back/Next. The same composable runs on phones, in the desktop preview and in the browser.
 */
@Composable
public fun InterviewScreen(
    session: SurveySession,
    onAction: (InterviewAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val question = session.currentQuestion
    Column(modifier.fillMaxSize().imePadding()) {
        InterviewProgress(session)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val scroll = rememberScrollState()
            LaunchedEffect(session.position) { scroll.scrollTo(0) }
            // Bring a new flag, or a blocked "Next", into view: the card sits below the answers.
            val flagIds = session.currentFlags.map { it.id }
            LaunchedEffect(flagIds, session.showRequiredErrors) {
                if (flagIds.isNotEmpty()) {
                    withFrameNanos { }
                    scroll.animateScrollTo(scroll.maxValue)
                }
            }
            Column(
                modifier = Modifier
                    .widthIn(max = FieldnoteTheme.sizes.contentMaxWidth)
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(Spacing.m),
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                when {
                    question?.type == QuestionType.Consent -> ConsentContent(question, onAction)
                    question != null -> QuestionContent(question, session, onAction)
                    session.position == Position.Review -> ReviewContent(session, onAction)
                    else -> Unit
                }
            }
        }
        if (question != null && question.type != QuestionType.Consent) {
            NavigationBar(session, onAction)
        }
    }
}

@Composable
private fun InterviewProgress(session: SurveySession) {
    val relevant = session.relevantQuestions
    val index = session.currentQuestion?.let { current -> relevant.indexOfFirst { it.id == current.id } + 1 }
    val section = session.currentQuestion?.let { session.survey.sectionOf(it.id)?.title }
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.s)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                section ?: if (session.position == Position.Review) "Review" else session.survey.title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            if (index != null) {
                Text(
                    "Question $index of ${relevant.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        LinearProgressIndicator(
            progress = { session.progress },
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.s),
        )
    }
}

@Composable
private fun QuestionContent(question: Question, session: SurveySession, onAction: (InterviewAction) -> Unit) {
    Text(
        question.label,
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.semantics { heading() },
    )
    if (question.hint.isNotBlank()) {
        Text(
            question.hint,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (!question.required) {
        Text(
            "Optional",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    val problem = session.currentProblem
    QuestionInput(
        question = question,
        answer = session.answerOf(question.id),
        error = problem?.message,
        onAnswer = { onAction(InterviewAction.SetAnswer(question.id, it)) },
        onDone = { onAction(InterviewAction.Next) },
    )
    problem?.let { InlineError(it.message) }
    session.currentFlags.forEach { flag -> FlagCard(flag, session, onAction) }
}

@Composable
private fun NavigationBar(session: SurveySession, onAction: (InterviewAction) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column {
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth().padding(Spacing.m),
                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                SecondaryButton(
                    "Back",
                    { onAction(InterviewAction.Back) },
                    modifier = Modifier.weight(1f),
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    enabled = session.canGoBack,
                )
                PrimaryButton(
                    "Next",
                    { onAction(InterviewAction.Next) },
                    modifier = Modifier.weight(2f),
                    icon = Icons.AutoMirrored.Filled.ArrowForward,
                )
            }
        }
    }
}
