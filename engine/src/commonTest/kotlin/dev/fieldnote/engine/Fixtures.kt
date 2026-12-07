package dev.fieldnote.engine

import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.Choice
import dev.fieldnote.engine.model.QualityRule
import dev.fieldnote.engine.model.Question
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Section
import dev.fieldnote.engine.model.Severity
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.model.SurveySettings
import kotlin.time.Instant

/** Shared test data. */
object Fixtures {
    fun at(seconds: Long): Instant = Instant.fromEpochSeconds(1_800_000_000L + seconds)

    val maritalChoices = listOf(
        Choice("never", "Never married"),
        Choice("married_20y", "Married 20+ years"),
    )

    /** consent → age → marital → owns_phone → [phone_types if yes] → children (constraint) → grid of 4. */
    val survey = Survey(
        id = "test",
        title = "Test survey",
        sections = listOf(
            Section("s0", "Consent", listOf(Question("consent", QuestionType.Consent, "Consent"))),
            Section(
                "s1",
                "Person",
                listOf(
                    Question("respondent_id", QuestionType.ShortText, "Respondent ID"),
                    Question("age", QuestionType.Integer, "Age", min = 0.0, max = 120.0),
                    Question("marital", QuestionType.SingleChoice, "Marital status", choices = maritalChoices),
                    Question("owns_phone", QuestionType.YesNo, "Owns a phone?"),
                    Question(
                        "phone_types",
                        QuestionType.MultipleChoice,
                        "Phone types",
                        choices = listOf(Choice("basic", "Basic"), Choice("smart", "Smartphone")),
                        relevantIf = "owns_phone == \"yes\"",
                    ),
                    Question(
                        "household",
                        QuestionType.Integer,
                        "Household size",
                        min = 1.0,
                    ),
                    Question(
                        "children",
                        QuestionType.Integer,
                        "Children",
                        required = false,
                        constraint = ". < household",
                        constraintMessage = "Fewer than household",
                    ),
                ),
            ),
            Section(
                "s2",
                "Grid",
                (1..4).map { index ->
                    Question(
                        "g$index",
                        QuestionType.SingleChoice,
                        "Grid $index",
                        choices = listOf(Choice("1", "Bad"), Choice("2", "Good")),
                        grid = "services",
                    )
                },
            ),
        ),
        qualityRules = listOf(
            QualityRule(
                "age_marriage",
                "age < 30 && marital == \"married_20y\"",
                "Age is {age} but marital status is {marital}",
                Severity.Error,
            ),
        ),
        settings = SurveySettings(minDurationSeconds = 60, respondentIdQuestion = "respondent_id"),
    )

    val yes = Answer.Selected("yes")
    val no = Answer.Selected("no")

    fun whole(value: Long) = Answer.Whole(value)

    fun choice(code: String) = Answer.Selected(code)
}
