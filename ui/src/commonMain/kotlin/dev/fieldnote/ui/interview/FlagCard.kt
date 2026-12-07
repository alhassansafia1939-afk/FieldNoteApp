package dev.fieldnote.ui.interview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import dev.fieldnote.engine.model.Severity
import dev.fieldnote.engine.session.AnswerFormatter
import dev.fieldnote.engine.session.Flag
import dev.fieldnote.engine.session.SurveySession
import dev.fieldnote.ui.components.PrimaryButton
import dev.fieldnote.ui.components.QuietButton
import dev.fieldnote.ui.components.SecondaryButton
import dev.fieldnote.ui.theme.FieldnoteTheme
import dev.fieldnote.ui.theme.Spacing

/**
 * An inline quality flag with its two ways out: correct one of the involved answers, or confirm
 * the answers are right with a short note.
 */
@Composable
internal fun FlagCard(
    flag: Flag,
    session: SurveySession,
    onAction: (InterviewAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isError = flag.severity == Severity.Error
    val container = if (isError) MaterialTheme.colorScheme.errorContainer else FieldnoteTheme.status.warningContainer
    val content = if (isError) MaterialTheme.colorScheme.onErrorContainer else FieldnoteTheme.status.onWarningContainer
    var mode by remember(flag.id) { mutableStateOf(FlagCardMode.Idle) }
    var note by remember(flag.id) { mutableStateOf("") }
    val confirmedNote = session.confirmationNote(flag)

    Surface(
        color = container,
        contentColor = content,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s + Spacing.xs)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s)
            ) {
                Icon(Icons.Filled.Warning, contentDescription = null)
                Text(
                    if (isError) "Contradiction: please check" else "Unusual answer: please check",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(flag.message, style = MaterialTheme.typography.bodyLarge)
            when {
                confirmedNote != null -> ConfirmedNote(confirmedNote)
                mode == FlagCardMode.Correcting -> CorrectionChoices(
                    flag,
                    session,
                    onAction
                ) { mode = FlagCardMode.Idle }
                mode == FlagCardMode.Confirming -> NoteEntry(
                    note = note,
                    onNoteChange = { note = it },
                    onCancel = { mode = FlagCardMode.Idle },
                    onConfirm = { onAction(InterviewAction.Confirm(flag.id, note)) },
                )
                else -> FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s)
                ) {
                    SecondaryButton("Correct answer", { mode = FlagCardMode.Correcting }, icon = Icons.Filled.Edit)
                    PrimaryButton(
                        "Confirm as correct",
                        { mode = FlagCardMode.Confirming },
                        icon = Icons.Filled.CheckCircle
                    )
                }
            }
        }
    }
}

private enum class FlagCardMode { Idle, Correcting, Confirming }

@Composable
private fun ConfirmedNote(note: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null)
        Text("Confirmed as correct: “$note”", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun CorrectionChoices(
    flag: Flag,
    session: SurveySession,
    onAction: (InterviewAction) -> Unit,
    onDone: () -> Unit
) {
    Text("Which answer is wrong?", style = MaterialTheme.typography.titleSmall)
    val current = session.currentQuestion?.id
    flag.questionIds.mapNotNull { session.survey.question(it) }.forEach { question ->
        val answer = AnswerFormatter.display(question, session.answerOf(question.id)).ifEmpty { "no answer" }
        SecondaryButton(
            text = "${question.label}: $answer",
            onClick = {
                if (question.id != current) onAction(InterviewAction.GoTo(question.id))
                onDone()
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    QuietButton("Cancel", onDone)
}

@Composable
private fun NoteEntry(note: String, onNoteChange: (String) -> Unit, onCancel: () -> Unit, onConfirm: () -> Unit) {
    // Keep the Confirm button visible above the on-screen keyboard while the note is typed:
    // scroll it into view whenever the keyboard's height changes while the field has focus.
    val buttons = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val keyboardHeight = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(focused, keyboardHeight) {
        if (focused) buttons.bringIntoView()
    }
    OutlinedTextField(
        value = note,
        onValueChange = onNoteChange,
        label = { Text("Why are these answers correct?") },
        supportingText = { Text("Required. For example: “checked the ID card”.") },
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        minLines = 2,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(
            onDone = { if (note.trim().length >= SurveySession.MIN_NOTE_LENGTH) onConfirm() }
        ),
    )
    Row(Modifier.bringIntoViewRequester(buttons), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        QuietButton("Cancel", onCancel)
        PrimaryButton(
            "Confirm",
            onConfirm,
            icon = Icons.Filled.CheckCircle,
            enabled = note.trim().length >= SurveySession.MIN_NOTE_LENGTH,
        )
    }
}
