package dev.fieldnote.engine.session

import dev.fieldnote.engine.Fixtures
import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.QuestionType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ValidationTest {
    private fun atAge() = SessionDriver().answerAndNext(Fixtures.yes).answerAndNext(Answer.Text("R-1")).expectAt("age")

    @Test
    fun requiredErrorAppearsOnlyAfterTryingToContinue() {
        val driver = atAge()
        assertNull(driver.session.currentProblem)
        driver.next().expectAt("age")
        assertEquals("This question needs an answer", driver.session.currentProblem?.message)
        assertTrue(driver.session.showRequiredErrors)
    }

    @Test
    fun rangeErrorsShowImmediately() {
        val driver = atAge().answer(Fixtures.whole(150))
        assertEquals("Enter a number from 0 to 120", driver.session.currentProblem?.message)
        driver.next().expectAt("age")
    }

    @Test
    fun boundaryValuesAreAccepted() {
        atAge().answerAndNext(Fixtures.whole(0)).expectAt("marital")
        atAge().answerAndNext(Fixtures.whole(120)).expectAt("marital")
    }

    @Test
    fun constraintUsesOtherAnswers() {
        val driver = SessionDriver().fillPerson().goTo("children").answer(Fixtures.whole(4))
        assertEquals("Fewer than household", driver.session.currentProblem?.message)
        driver.answer(Fixtures.whole(3)).next().expectAt("g1")
    }

    @Test
    fun optionalQuestionsCanBeLeftEmpty() {
        SessionDriver().fillPerson().goTo("children").answer(null).next().expectAt("g1")
    }

    @Test
    fun blankTextCountsAsUnanswered() {
        val driver = SessionDriver().answerAndNext(Fixtures.yes).answer(Answer.Text("   "))
        assertTrue("respondent_id" !in driver.session.answers)
        driver.next().expectAt("respondent_id")
    }

    @Test
    fun unknownChoiceCodesAreInvalid() {
        val driver = atAge().answerAndNext(Fixtures.whole(30)).answer(Fixtures.choice("unknown"))
        assertEquals("Choose one of the options", driver.session.currentProblem?.message)
    }

    @Test
    fun reviewListsUnansweredQuestionsAfterRelevanceChanges() {
        val driver = SessionDriver().fillPerson(phone = false).fillGrid("1", "2", "1", "2")
        driver.goTo("owns_phone").answer(Fixtures.yes)
        val issue = driver.session.reviewIssues.single()
        assertIs<ReviewIssue.Unanswered>(issue)
        assertEquals("phone_types", issue.questionId)
    }

    @Test
    fun answerInputParsesTypedText() {
        assertEquals(InputResult.Valid(Answer.Whole(42)), AnswerInput.parse(QuestionType.Integer, " 42 "))
        assertIs<InputResult.Invalid>(AnswerInput.parse(QuestionType.Integer, "4.2"))
        assertEquals(InputResult.Valid(Answer.Decimal(2.5)), AnswerInput.parse(QuestionType.Decimal, "2,5"))
        assertIs<InputResult.Invalid>(AnswerInput.parse(QuestionType.Decimal, "abc"))
        assertIs<InputResult.Valid>(AnswerInput.parse(QuestionType.Date, "2026-12-07"))
        assertIs<InputResult.Invalid>(AnswerInput.parse(QuestionType.Date, "07/12/2026"))
        assertEquals(InputResult.Valid(null), AnswerInput.parse(QuestionType.Integer, "  "))
        assertEquals("2.5", AnswerInput.format(Answer.Decimal(2.5)))
        assertEquals("3", AnswerInput.format(Answer.Decimal(3.0)))
    }
}
