package dev.fieldnote.ui.interview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.Question
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.session.AnswerFormatter
import dev.fieldnote.engine.session.AnswerInput
import dev.fieldnote.engine.session.InputResult
import dev.fieldnote.ui.components.ChoiceRow
import dev.fieldnote.ui.theme.Spacing
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** The input for one question, chosen by its type. */
@Composable
internal fun QuestionInput(
    question: Question,
    answer: Answer?,
    error: String?,
    onAnswer: (Answer?) -> Unit,
    onDone: () -> Unit,
) {
    when (question.type) {
        QuestionType.SingleChoice, QuestionType.YesNo, QuestionType.Consent -> SingleChoiceInput(
            question,
            answer,
            onAnswer
        )
        QuestionType.MultipleChoice -> MultipleChoiceInput(question, answer, onAnswer)
        QuestionType.Date -> DateInput(question, answer, error, onAnswer)
        else -> TextInput(question, answer, error, onAnswer, onDone)
    }
}

@Composable
private fun SingleChoiceInput(question: Question, answer: Answer?, onAnswer: (Answer?) -> Unit) {
    val selected = (answer as? Answer.Selected)?.code
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        question.effectiveChoices.forEach { choice ->
            ChoiceRow(
                choice.label,
                selected == choice.code,
                multiple = false,
                onClick = { onAnswer(Answer.Selected(choice.code)) }
            )
        }
    }
}

@Composable
private fun MultipleChoiceInput(question: Question, answer: Answer?, onAnswer: (Answer?) -> Unit) {
    val selected = (answer as? Answer.MultiSelected)?.codes.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        question.choices.forEach { choice ->
            val isSelected = choice.code in selected
            ChoiceRow(choice.label, isSelected, multiple = true, onClick = {
                val updated = question.choices.map { it.code }.filter { code ->
                    if (code == choice.code) !isSelected else code in selected
                }
                onAnswer(Answer.MultiSelected(updated))
            })
        }
    }
}

@Composable
private fun TextInput(
    question: Question,
    answer: Answer?,
    error: String?,
    onAnswer: (Answer?) -> Unit,
    onDone: () -> Unit
) {
    var text by remember(question.id) { mutableStateOf(AnswerInput.format(answer)) }
    var inputError by remember(question.id) { mutableStateOf<String?>(null) }
    val keyboardType = when (question.type) {
        QuestionType.Integer -> KeyboardType.Number
        QuestionType.Decimal -> KeyboardType.Decimal
        else -> KeyboardType.Text
    }
    val longText = question.type == QuestionType.LongText
    OutlinedTextField(
        value = text,
        onValueChange = { value ->
            text = value
            when (val result = AnswerInput.parse(question.type, value)) {
                is InputResult.Valid -> {
                    inputError = null
                    onAnswer(result.answer)
                }
                is InputResult.Invalid -> {
                    inputError = result.message
                    onAnswer(null)
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
        singleLine = !longText,
        minLines = if (longText) LONG_TEXT_LINES else 1,
        isError = (inputError ?: error) != null,
        supportingText = rangeHint(question)?.let { hint -> { Text(hint) } },
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            capitalization = if (keyboardType == KeyboardType.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
            imeAction = if (longText) ImeAction.Default else ImeAction.Next,
        ),
        keyboardActions = KeyboardActions(onNext = { onDone() }),
    )
    inputError?.let { InlineError(it) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateInput(question: Question, answer: Answer?, error: String?, onAnswer: (Answer?) -> Unit) {
    var text by remember(question.id) { mutableStateOf(AnswerInput.format(answer)) }
    var inputError by remember(question.id) { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = text,
        onValueChange = { value ->
            text = value
            when (val result = AnswerInput.parse(QuestionType.Date, value)) {
                is InputResult.Valid -> {
                    inputError = null
                    onAnswer(result.answer)
                }
                is InputResult.Invalid -> {
                    inputError = result.message
                    onAnswer(null)
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        isError = (inputError ?: error) != null,
        placeholder = { Text("YYYY-MM-DD") },
        trailingIcon = {
            IconButton(
                onClick = { picking = true }
            ) { Icon(Icons.Filled.DateRange, contentDescription = "Pick a date") }
        },
    )
    inputError?.let { InlineError(it) }
    if (picking) {
        val initial = (answer as? Answer.Day)?.value?.atStartOfDayIn(TimeZone.UTC)?.toEpochMilliseconds()
        val state = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        val date = Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date
                        text = date.toString()
                        inputError = null
                        onAnswer(Answer.Day(date))
                    }
                    picking = false
                }) { Text("Choose") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
}

private fun rangeHint(question: Question): String? {
    val min = question.min?.let(AnswerFormatter::formatNumber)
    val max = question.max?.let(AnswerFormatter::formatNumber)
    return when {
        min != null && max != null -> "From $min to $max"
        min != null -> "At least $min"
        max != null -> "At most $max"
        else -> null
    }
}

private const val LONG_TEXT_LINES = 4
