package dev.fieldnote.ui.interview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.Question
import dev.fieldnote.ui.components.PrimaryButton
import dev.fieldnote.ui.components.SecondaryButton
import dev.fieldnote.ui.theme.Spacing

/** The consent screen: the study explained, then agree to start or decline to end. */
@Composable
internal fun ConsentContent(question: Question, onAction: (InterviewAction) -> Unit) {
    var confirmDecline by remember { mutableStateOf(false) }
    Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    Text(question.label, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
    if (question.hint.isNotBlank()) Text(question.hint, style = MaterialTheme.typography.bodyLarge)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        PrimaryButton(
            "Agree and start",
            {
                onAction(InterviewAction.SetAnswer(question.id, Answer.Selected(Question.YES)))
                onAction(InterviewAction.Next)
            },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Filled.Check,
        )
        SecondaryButton(
            "Decline",
            { confirmDecline = true },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Filled.Close
        )
    }
    if (confirmDecline) {
        AlertDialog(
            onDismissRequest = { confirmDecline = false },
            title = { Text("End the interview?") },
            text = { Text("Only the refusal will be recorded. No other answers are kept.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDecline = false
                    onAction(InterviewAction.Decline)
                }) { Text("End interview") }
            },
            dismissButton = { TextButton(onClick = { confirmDecline = false }) { Text("Go back") } },
        )
    }
}
