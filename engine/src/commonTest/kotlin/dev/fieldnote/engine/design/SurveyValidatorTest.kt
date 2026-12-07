package dev.fieldnote.engine.design

import dev.fieldnote.engine.Fixtures
import dev.fieldnote.engine.model.Choice
import dev.fieldnote.engine.model.QualityRule
import dev.fieldnote.engine.model.Question
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Section
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.templates.SurveyTemplate
import dev.fieldnote.engine.templates.SurveyTemplates
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SurveyValidatorTest {
    private fun withQuestions(vararg questions: Question) = Survey(
        "s",
        "Title",
        sections = listOf(Section("a", "A", questions.toList()))
    )

    private fun messages(survey: Survey) = SurveyValidator.validate(survey).map { it.message }

    @Test
    fun templatesAndFixtureArePublishable() {
        SurveyTemplate.entries.forEach { template ->
            val survey = SurveyTemplates.create(template, "t")
            assertEquals(emptyList(), SurveyValidator.validate(survey), template.name)
        }
        assertTrue(SurveyValidator.isPublishable(Fixtures.survey))
    }

    @Test
    fun requiresTitleAndQuestions() {
        assertEquals(listOf("The survey needs a title", "Add at least one question"), messages(Survey("s", " ")))
    }

    @Test
    fun rejectsBadAndDuplicateIds() {
        val survey = withQuestions(
            Question("Age", QuestionType.Integer, "Age"),
            Question("x", QuestionType.Integer, "X"),
            Question("x", QuestionType.Integer, "X again"),
        )
        val found = messages(survey)
        assertTrue("Ids must start with a letter and use only a-z, 0-9 and _" in found)
        assertTrue("The id 'x' is used twice" in found)
    }

    @Test
    fun checksChoices() {
        val survey = withQuestions(
            Question("a", QuestionType.SingleChoice, "A", choices = listOf(Choice("1", "One"))),
            Question("b", QuestionType.MultipleChoice, "B", choices = listOf(Choice("1", "One"), Choice("1", "Uno"))),
        )
        val found = messages(survey)
        assertTrue("Add at least two choices" in found)
        assertTrue("The choice code '1' is used twice" in found)
    }

    @Test
    fun checksExpressionsWithPositions() {
        val survey = withQuestions(
            Question("a", QuestionType.Integer, "A", relevantIf = "b >"),
            Question("b", QuestionType.Integer, "B", constraint = ". > c"),
        )
        val found = SurveyValidator.validate(survey)
        assertTrue(
            found.any { it.location == "question a, show if" && it.message == "Expression ends too early (at position 4)" }
        )
        assertTrue(
            found.any { it.location == "question b, constraint" && it.message.startsWith("There is no question with the id 'c'") }
        )
    }

    @Test
    fun choiceCodeTyposAreWarningsNotErrors() {
        val survey = Fixtures.survey.copy(
            qualityRules = listOf(QualityRule("r", "marital == \"maried\"", "Message")),
        )
        val issues = SurveyValidator.validate(survey)
        assertEquals(1, issues.size)
        assertFalse(issues.single().isError)
        assertTrue(SurveyValidator.isPublishable(survey))
    }

    @Test
    fun rejectsBuiltInRuleIdsAndEmptyMessages() {
        val survey = Fixtures.survey.copy(qualityRules = listOf(QualityRule("_mine", "age > 1", " ")))
        val found = messages(survey)
        assertTrue("Rule ids cannot start with '_'" in found)
        assertTrue("The flag message is empty" in found)
    }

    @Test
    fun consentMustComeFirst() {
        val survey = withQuestions(
            Question("a", QuestionType.Integer, "A"),
            Question("c", QuestionType.Consent, "Consent"),
        )
        assertTrue("The consent question must be the first question" in messages(survey))
    }

    @Test
    fun rejectsInvertedRangesAndUnknownRespondentId() {
        val survey = withQuestions(Question("a", QuestionType.Integer, "A", min = 5.0, max = 1.0))
            .copy(settings = Fixtures.survey.settings.copy(respondentIdQuestion = "nope"))
        val found = messages(survey)
        assertTrue("The minimum is larger than the maximum" in found)
        assertTrue("The respondent ID question 'nope' does not exist" in found)
    }
}
