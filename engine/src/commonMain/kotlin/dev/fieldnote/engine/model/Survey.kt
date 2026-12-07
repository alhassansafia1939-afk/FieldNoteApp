package dev.fieldnote.engine.model

import kotlinx.serialization.Serializable

/**
 * A complete survey definition: what the enumerator asks, in which order, and which
 * quality rules run during the interview.
 *
 * Surveys are plain data and serialize to JSON, so the same definition travels from the
 * researcher's laptop to every phone and browser unchanged.
 *
 * @property id stable identifier, also used in export file names.
 * @property version incremented every time the researcher publishes a change.
 * @property sections ordered groups of questions.
 * @property qualityRules cross-question checks that flag suspicious answer combinations.
 */
@Serializable
public data class Survey(
    val id: String,
    val title: String,
    val version: Int = 1,
    val description: String = "",
    val sections: List<Section> = emptyList(),
    val qualityRules: List<QualityRule> = emptyList(),
    val settings: SurveySettings = SurveySettings(),
) {
    /** All questions in interview order, across sections. */
    val questions: List<Question> get() = sections.flatMap { it.questions }

    /** Returns the question with the given [id], or `null` if there is none. */
    public fun question(id: String): Question? = questions.firstOrNull { it.id == id }

    /** Returns the section that contains the question with the given [questionId]. */
    public fun sectionOf(questionId: String): Section? = sections.firstOrNull { section ->
        section.questions.any { it.id == questionId }
    }
}

/**
 * A titled group of questions. A section may be skipped as a whole with [relevantIf].
 */
@Serializable
public data class Section(
    val id: String,
    val title: String,
    val questions: List<Question> = emptyList(),
    val relevantIf: String? = null,
)

/**
 * Survey-wide behaviour of the built-in quality checks.
 *
 * @property minDurationSeconds interviews completed faster than this are flagged as rushed.
 * @property respondentIdQuestion the question whose answer identifies a respondent; a value
 * already used on the same device is flagged as a possible duplicate.
 * @property straightLiningMinItems minimum number of answered questions in a grid before
 * identical answers are flagged as straight-lining.
 * @property targetResponses the number of responses the study aims for, shown on the dashboard.
 */
@Serializable
public data class SurveySettings(
    val minDurationSeconds: Int = DEFAULT_MIN_DURATION_SECONDS,
    val respondentIdQuestion: String? = null,
    val straightLiningMinItems: Int = DEFAULT_STRAIGHT_LINING_ITEMS,
    val targetResponses: Int = 0,
) {
    public companion object {
        /** Two minutes: faster than any real interview of a useful length. */
        public const val DEFAULT_MIN_DURATION_SECONDS: Int = 120

        /** Fewer than four identical grid answers is normal, not suspicious. */
        public const val DEFAULT_STRAIGHT_LINING_ITEMS: Int = 4
    }
}
