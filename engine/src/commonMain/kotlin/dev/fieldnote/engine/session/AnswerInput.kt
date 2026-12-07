package dev.fieldnote.engine.session

import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.QuestionType
import kotlinx.datetime.LocalDate

/** The result of turning typed text into an [Answer]. */
public sealed interface InputResult {
    /** The text is a valid answer; [answer] is `null` when the field is empty. */
    public data class Valid(val answer: Answer?) : InputResult

    /** The text cannot be an answer of this type; [message] tells the user what to type. */
    public data class Invalid(val message: String) : InputResult
}

/** Parses what the user typed into a typed answer, shared by every platform's input fields. */
public object AnswerInput {
    /** Parses [text] typed into a question of [type]. */
    public fun parse(type: QuestionType, text: String): InputResult {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return InputResult.Valid(null)
        return when (type) {
            QuestionType.Integer -> trimmed.toLongOrNull()
                ?.let { InputResult.Valid(Answer.Whole(it)) }
                ?: InputResult.Invalid("Enter a whole number, such as 42")
            QuestionType.Decimal -> trimmed.replace(',', '.').toDoubleOrNull()
                ?.takeIf { it.isFinite() }
                ?.let { InputResult.Valid(Answer.Decimal(it)) }
                ?: InputResult.Invalid("Enter a number, such as 3.5")
            QuestionType.Date -> parseDate(trimmed)
            QuestionType.ShortText, QuestionType.LongText -> InputResult.Valid(Answer.Text(text))
            else -> InputResult.Valid(Answer.Selected(trimmed))
        }
    }

    /** Returns the text to show in an input field for an existing [answer]. */
    public fun format(answer: Answer?): String = when (answer) {
        null -> ""
        is Answer.Text -> answer.value
        is Answer.Whole -> answer.value.toString()
        is Answer.Decimal -> AnswerFormatter.formatNumber(answer.value)
        is Answer.Selected -> answer.code
        is Answer.MultiSelected -> answer.codes.joinToString(",")
        is Answer.Day -> answer.value.toString()
    }

    private fun parseDate(text: String): InputResult = try {
        InputResult.Valid(Answer.Day(LocalDate.parse(text)))
    } catch (_: IllegalArgumentException) {
        InputResult.Invalid("Enter a date as YYYY-MM-DD, such as 2026-12-07")
    }
}
