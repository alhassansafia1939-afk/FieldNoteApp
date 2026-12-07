package dev.fieldnote.engine.design

import dev.fieldnote.engine.Fixtures
import dev.fieldnote.engine.model.QualityRule
import dev.fieldnote.engine.model.QuestionType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SurveyEditsTest {
    private val survey = Fixtures.survey

    @Test
    fun addsQuestionsWithUniqueIdsAndDefaultChoices() {
        val (first, id) = SurveyEdits.addQuestion(survey, "s1", QuestionType.SingleChoice)
        val (second, otherId) = SurveyEdits.addQuestion(first, "s1", QuestionType.Integer)
        assertTrue(id != otherId)
        assertEquals(2, second.question(id)?.choices?.size)
        assertEquals(otherId, second.sections[1].questions.last().id)
        assertTrue(SurveyValidator.isPublishable(second))
    }

    @Test
    fun editingClearsTheAiLabel() {
        val labelled = SurveyEdits.updateQuestion(survey, "age", { it }).let { edited ->
            edited.copy(
                sections = edited.sections.map { s ->
                    s.copy(
                        questions = s.questions.map { it.copy(aiGenerated = true) }
                    )
                }
            )
        }
        val edited = SurveyEdits.updateQuestion(labelled, "age") { it.copy(label = "Age in years") }
        assertFalse(edited.question("age")?.aiGenerated ?: true)
        assertTrue(edited.question("marital")?.aiGenerated ?: false)
    }

    @Test
    fun renamingUpdatesEveryReference() {
        val renamed = SurveyEdits.renameQuestion(survey, "household", "hh_size")
        assertNull(renamed.question("household"))
        assertEquals(". < hh_size", renamed.question("children")?.constraint)
        val withRule = SurveyEdits.renameQuestion(survey, "age", "age_years")
        assertEquals("age_years < 30 && marital == \"married_20y\"", withRule.qualityRules.single().condition)
        assertEquals("Age is {age_years} but marital status is {marital}", withRule.qualityRules.single().message)
        assertTrue(SurveyValidator.isPublishable(withRule))
    }

    @Test
    fun renamingDoesNotTouchTextOrLongerIds() {
        val base = SurveyEdits.updateQuestion(survey, "children") {
            it.copy(constraint = ". < household && \"household\" != \"x\"")
        }
        val renamed = SurveyEdits.renameQuestion(base, "household", "hh")
        assertEquals(". < hh && \"household\" != \"x\"", renamed.question("children")?.constraint)
    }

    @Test
    fun renamingToAnExistingIdIsRefused() {
        assertEquals(survey, SurveyEdits.renameQuestion(survey, "age", "marital"))
    }

    @Test
    fun renamingTheRespondentIdQuestionUpdatesSettings() {
        assertEquals("rid", SurveyEdits.renameQuestion(survey, "respondent_id", "rid").settings.respondentIdQuestion)
    }

    @Test
    fun movesQuestionsWithinAndAcrossSections() {
        val down = SurveyEdits.moveQuestion(survey, "age", 1)
        assertEquals(listOf("respondent_id", "marital", "age"), down.sections[1].questions.take(3).map { it.id })
        val acrossUp = SurveyEdits.moveQuestion(survey, "respondent_id", -1)
        assertEquals(listOf("consent", "respondent_id"), acrossUp.sections[0].questions.map { it.id })
        val acrossDown = SurveyEdits.moveQuestion(survey, "children", 1)
        assertEquals("children", acrossDown.sections[2].questions.first().id)
        assertEquals(survey, SurveyEdits.moveQuestion(survey, "g4", 1))
    }

    @Test
    fun removingAQuestionClearsTheRespondentSetting() {
        val removed = SurveyEdits.removeQuestion(survey, "respondent_id")
        assertNull(removed.question("respondent_id"))
        assertNull(removed.settings.respondentIdQuestion)
    }

    @Test
    fun sectionsCanBeAddedRenamedAndRemoved() {
        val (added, id) = SurveyEdits.addSection(survey)
        val renamed = SurveyEdits.renameSection(added, id, "Extra")
        assertEquals("Extra", renamed.sections.last().title)
        val conditional = SurveyEdits.setSectionRelevance(renamed, id, "age > 18")
        assertEquals("age > 18", conditional.sections.last().relevantIf)
        assertNull(SurveyEdits.setSectionRelevance(conditional, id, " ").sections.last().relevantIf)
        val removed = SurveyEdits.removeSection(survey, "s2")
        assertTrue(removed.questions.none { it.grid != null })
    }

    @Test
    fun rulesCanBeAddedEditedAndMerged() {
        val (added, id) = SurveyEdits.addRule(survey)
        val edited = SurveyEdits.updateRule(added, id) { it.copy(condition = "age > 100") }
        assertEquals("age > 100", edited.qualityRules.last().condition)
        val merged = SurveyEdits.addRules(
            edited,
            listOf(QualityRule("age_marriage", "age > 1", "m", aiGenerated = true))
        )
        assertEquals(3, merged.qualityRules.map { it.id }.toSet().size)
        val accepted = SurveyEdits.acceptAll(merged)
        assertTrue(accepted.qualityRules.none { it.aiGenerated })
        assertNotNull(SurveyEdits.removeRule(accepted, id).qualityRules.none { it.id == id })
    }
}
