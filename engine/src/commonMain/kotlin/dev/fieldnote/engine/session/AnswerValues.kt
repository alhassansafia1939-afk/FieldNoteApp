package dev.fieldnote.engine.session

import dev.fieldnote.engine.expr.Value
import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.Question

/** Converts an answer into the value expressions see. Blank answers count as missing. */
public fun Answer?.toValue(): Value = when (this) {
    null -> Value.Missing
    is Answer.Text -> if (value.isBlank()) Value.Missing else Value.Text(value)
    is Answer.Whole -> Value.Number(value.toDouble())
    is Answer.Decimal -> Value.Number(value)
    is Answer.Selected -> Value.Text(code)
    is Answer.MultiSelected -> if (codes.isEmpty()) Value.Missing else Value.ListOf(codes.map(Value::Text))
    is Answer.Day -> Value.Text(value.toString())
}

/** Formats answers for people: choice labels instead of codes, whole numbers without decimals. */
public object AnswerFormatter {
    /** Returns a readable form of [answer] to [question], or an empty string when unanswered. */
    public fun display(question: Question, answer: Answer?): String = when (answer) {
        null -> ""
        is Answer.Text -> answer.value
        is Answer.Whole -> answer.value.toString()
        is Answer.Decimal -> formatNumber(answer.value)
        is Answer.Selected -> question.choiceLabel(answer.code)
        is Answer.MultiSelected -> answer.codes.joinToString(", ") { question.choiceLabel(it) }
        is Answer.Day -> answer.value.toString()
    }

    /** Formats a number without a trailing `.0` when it is whole. */
    public fun formatNumber(value: Double): String {
        val whole = value.toLong()
        return if (whole.toDouble() == value) whole.toString() else value.toString()
    }
}
