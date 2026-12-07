package dev.fieldnote.engine.templates

import dev.fieldnote.engine.model.Choice
import dev.fieldnote.engine.model.QualityRule
import dev.fieldnote.engine.model.Question
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Section
import dev.fieldnote.engine.model.Severity

/** Small helpers that keep the built-in templates readable. */
internal object SurveyDsl {
    fun section(id: String, title: String, vararg questions: Question): Section = Section(id, title, questions.toList())

    fun consent(text: String): Question = Question(
        id = "consent",
        type = QuestionType.Consent,
        label = "Consent to take part",
        hint = text,
    )

    fun single(id: String, label: String, vararg choices: Pair<String, String>, hint: String = ""): Question =
        Question(
            id,
            QuestionType.SingleChoice,
            label,
            hint = hint,
            choices = choices.map { Choice(it.first, it.second) }
        )

    fun multiple(id: String, label: String, vararg choices: Pair<String, String>, hint: String = ""): Question =
        Question(
            id,
            QuestionType.MultipleChoice,
            label,
            hint = hint,
            choices = choices.map { Choice(it.first, it.second) }
        )

    fun integer(id: String, label: String, min: Double? = null, max: Double? = null, hint: String = ""): Question =
        Question(id, QuestionType.Integer, label, hint = hint, min = min, max = max)

    fun decimal(id: String, label: String, min: Double? = null, max: Double? = null, hint: String = ""): Question =
        Question(id, QuestionType.Decimal, label, hint = hint, min = min, max = max)

    fun text(id: String, label: String, hint: String = ""): Question = Question(id, QuestionType.ShortText, label, hint)

    fun longText(id: String, label: String): Question = Question(id, QuestionType.LongText, label, required = false)

    fun yesNo(id: String, label: String, hint: String = ""): Question = Question(id, QuestionType.YesNo, label, hint)

    fun date(id: String, label: String): Question = Question(id, QuestionType.Date, label)

    fun rule(id: String, condition: String, message: String, severity: Severity = Severity.Warning): QualityRule =
        QualityRule(id, condition, message, severity)

    private val satisfactionScale: List<Choice> = listOf(
        Choice("1", "Very dissatisfied"),
        Choice("2", "Dissatisfied"),
        Choice("3", "Neither"),
        Choice("4", "Satisfied"),
        Choice("5", "Very satisfied"),
    )

    fun satisfaction(id: String, label: String, grid: String): Question =
        Question(id, QuestionType.SingleChoice, label, choices = satisfactionScale, grid = grid)
}
