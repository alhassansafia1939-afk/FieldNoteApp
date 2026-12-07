package dev.fieldnote.engine.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One question of a survey.
 *
 * @property id variable name used in expressions and as the CSV column name.
 * @property label the question text read to the respondent.
 * @property hint extra guidance shown below the label.
 * @property choices answer options for choice questions, each with a stable code.
 * @property min smallest allowed value for numeric questions.
 * @property max largest allowed value for numeric questions.
 * @property relevantIf skip logic: the question is only asked when this expression is true.
 * @property constraint validation expression; `.` refers to this question's own answer.
 * @property constraintMessage message shown when [constraint] is false.
 * @property grid questions sharing a grid name are checked together for straight-lining.
 * @property aiGenerated true until the researcher edits or accepts an AI-drafted question.
 */
@Serializable
public data class Question(
    val id: String,
    val type: QuestionType,
    val label: String,
    val hint: String = "",
    val required: Boolean = true,
    val choices: List<Choice> = emptyList(),
    val min: Double? = null,
    val max: Double? = null,
    val relevantIf: String? = null,
    val constraint: String? = null,
    val constraintMessage: String? = null,
    val grid: String? = null,
    val aiGenerated: Boolean = false,
) {
    /** Choices offered to the respondent, including the implicit ones of yes/no and consent. */
    val effectiveChoices: List<Choice>
        get() = when (type) {
            QuestionType.YesNo -> YES_NO_CHOICES
            QuestionType.Consent -> CONSENT_CHOICES
            else -> choices
        }

    /** Returns the label of the choice with [code], or the code itself when unknown. */
    public fun choiceLabel(code: String): String = effectiveChoices.firstOrNull { it.code == code }?.label ?: code

    public companion object {
        /** Code stored for "yes" and for consent given. */
        public const val YES: String = "yes"

        /** Code stored for "no" and for consent declined. */
        public const val NO: String = "no"

        private val YES_NO_CHOICES = listOf(Choice(YES, "Yes"), Choice(NO, "No"))
        private val CONSENT_CHOICES = listOf(Choice(YES, "I agree to take part"), Choice(NO, "I do not agree"))
    }
}

/** The kinds of questions Fieldnote can ask. */
@Serializable
public enum class QuestionType {
    @SerialName("single_choice")
    SingleChoice,

    @SerialName("multiple_choice")
    MultipleChoice,

    @SerialName("integer")
    Integer,

    @SerialName("decimal")
    Decimal,

    @SerialName("short_text")
    ShortText,

    @SerialName("long_text")
    LongText,

    @SerialName("date")
    Date,

    @SerialName("yes_no")
    YesNo,

    @SerialName("consent")
    Consent,
    ;

    /** True for question types answered by picking from a list of codes. */
    public val isChoice: Boolean get() = this == SingleChoice || this == MultipleChoice || this == YesNo || this == Consent

    /** True for numeric question types, where [Question.min] and [Question.max] apply. */
    public val isNumeric: Boolean get() = this == Integer || this == Decimal
}

/** One answer option: a stable [code] stored in the data and a human [label]. */
@Serializable
public data class Choice(
    val code: String,
    val label: String,
)
