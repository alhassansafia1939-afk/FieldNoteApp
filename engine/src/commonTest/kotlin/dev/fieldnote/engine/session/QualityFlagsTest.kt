package dev.fieldnote.engine.session

import dev.fieldnote.engine.Fixtures
import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.Severity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class QualityFlagsTest {
    private fun atContradiction(mode: SessionMode = SessionMode.Enumerator) = SessionDriver(mode = mode)
        .answerAndNext(Fixtures.yes)
        .answerAndNext(Answer.Text("R-1"))
        .answerAndNext(Fixtures.whole(15))
        .answer(Fixtures.choice("married_20y"))

    @Test
    fun ruleFiresOnTheQuestionThatTriggersIt() {
        val session = atContradiction().session
        val flag = session.currentFlags.single()
        assertEquals("age_marriage", flag.id)
        assertEquals(Severity.Error, flag.severity)
        assertEquals("marital", flag.anchorQuestionId)
        assertEquals(listOf("age", "marital"), flag.questionIds)
    }

    @Test
    fun messageShowsReadableAnswers() {
        assertEquals(
            "Age is 15 but marital status is Married 20+ years",
            atContradiction().session.currentFlags.single().message
        )
    }

    @Test
    fun ruleDoesNotFireBeforeItsQuestionsAreAnswered() {
        val driver = SessionDriver().answerAndNext(
            Fixtures.yes
        ).answerAndNext(Answer.Text("R-1")).answer(Fixtures.whole(15))
        assertTrue(driver.session.flags.isEmpty())
    }

    @Test
    fun unresolvedFlagBlocksNext() {
        atContradiction().next().expectAt("marital")
    }

    @Test
    fun correctingTheAnswerClearsTheFlag() {
        val driver = atContradiction().answer(Fixtures.choice("never"))
        assertTrue(driver.session.flags.isEmpty())
        driver.next().expectAt("owns_phone")
    }

    @Test
    fun correctingAnEarlierAnswerClearsTheFlag() {
        val driver = atContradiction().goTo("age").answer(Fixtures.whole(45))
        assertTrue(driver.session.flags.isEmpty())
    }

    @Test
    fun confirmingRequiresANote() {
        val driver = atContradiction().confirm("age_marriage", "  ")
        assertFalse(driver.session.isConfirmed(driver.session.flags.single()))
        driver.confirm("age_marriage", "ok")
        assertFalse(driver.session.isConfirmed(driver.session.flags.single()))
    }

    @Test
    fun confirmingWithANoteUnblocksNext() {
        val driver = atContradiction().confirm("age_marriage", "Child marriage, verified with ID card")
        val flag = driver.session.flags.single()
        assertTrue(driver.session.isConfirmed(flag))
        assertEquals("Child marriage, verified with ID card", driver.session.confirmationNote(flag))
        driver.next().expectAt("owns_phone")
    }

    @Test
    fun changingAnInvolvedAnswerDropsTheConfirmation() {
        val driver = atContradiction().confirm("age_marriage", "Verified with the respondent").next()
        driver.goTo("age").answer(Fixtures.whole(16))
        val flag = driver.session.flags.single()
        assertFalse(driver.session.isConfirmed(flag))
        assertEquals("Age is 16 but marital status is Married 20+ years", flag.message)
    }

    @Test
    fun unresolvedFlagsBlockCompletion() {
        val driver = atContradiction().confirm("age_marriage", "Verified with the respondent").next()
        driver.answerFor("age", Fixtures.whole(17))
        driver.answerAndNext(Fixtures.no).answerAndNext(Fixtures.whole(3)).answerAndNext(null)
            .fillGrid("1", "2", "1", "2")
        assertEquals(Position.Review, driver.session.position)
        assertIs<ReviewIssue.UnresolvedFlag>(driver.session.reviewIssues.single())
        assertFalse(driver.session.canComplete)
        driver.complete()
        assertEquals(Position.Review, driver.session.position)
    }

    @Test
    fun selfFillHidesFlagsAndDoesNotBlock() {
        val driver = atContradiction(SessionMode.SelfFill)
        assertTrue(driver.session.currentFlags.isEmpty())
        assertTrue(driver.session.unresolvedFlags.isEmpty())
        assertEquals(1, driver.session.flags.size)
        driver.next().expectAt("owns_phone")
    }

    @Test
    fun confirmIgnoresFlagsThatDoNotFire() {
        val driver = SessionDriver().confirm("age_marriage", "Not applicable here")
        assertTrue(driver.session.confirmations.isEmpty())
    }
}
