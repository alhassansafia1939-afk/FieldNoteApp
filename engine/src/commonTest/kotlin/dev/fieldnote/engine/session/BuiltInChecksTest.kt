package dev.fieldnote.engine.session

import dev.fieldnote.engine.Fixtures
import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.quality.BuiltInChecks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class BuiltInChecksTest {
    @Test
    fun straightLiningIsFlaggedOnTheLastGridQuestion() {
        val driver = SessionDriver().fillPerson().fillGrid("2", "2", "2").answer(Fixtures.choice("2"))
        val flag = driver.session.currentFlags.single()
        assertEquals(Flag.STRAIGHT_LINE_PREFIX + "services", flag.id)
        assertEquals("g4", flag.anchorQuestionId)
        assertTrue(flag.message.startsWith("All 4 questions in this group were answered \"Good\""))
    }

    @Test
    fun variedGridAnswersAreNotFlagged() {
        val driver = SessionDriver().fillPerson().fillGrid("2", "2", "1").answer(Fixtures.choice("2"))
        assertTrue(driver.session.flags.isEmpty())
    }

    @Test
    fun incompleteGridsAreNotFlagged() {
        val driver = SessionDriver().fillPerson().fillGrid("2", "2").answer(Fixtures.choice("2"))
        assertTrue(driver.session.flags.isEmpty())
    }

    @Test
    fun gridsSmallerThanTheMinimumAreNotFlagged() {
        val survey = Fixtures.survey.copy(settings = Fixtures.survey.settings.copy(straightLiningMinItems = 5))
        val driver = SessionDriver(survey).fillPerson().fillGrid("2", "2", "2").answer(Fixtures.choice("2"))
        assertTrue(driver.session.flags.isEmpty())
    }

    @Test
    fun duplicateRespondentIdIsFlagged() {
        val driver = SessionDriver(knownIds = setOf("r-1")).answerAndNext(Fixtures.yes).answer(Answer.Text("R-1"))
        val flag = driver.session.currentFlags.single()
        assertEquals(Flag.DUPLICATE_ID, flag.id)
        assertEquals("Respondent ID R-1 was already used in another interview on this device.", flag.message)
        driver.next().expectAt("respondent_id")
        driver.confirm(Flag.DUPLICATE_ID, "Second visit, agreed with supervisor").next().expectAt("age")
    }

    @Test
    fun newRespondentIdIsNotFlagged() {
        val driver = SessionDriver(knownIds = setOf("R-2")).answerAndNext(Fixtures.yes).answer(Answer.Text("R-1"))
        assertTrue(driver.session.flags.isEmpty())
    }

    @Test
    fun rushedInterviewIsFlaggedOnCompletion() {
        val survey = Fixtures.survey.copy(settings = Fixtures.survey.settings.copy(minDurationSeconds = 600))
        val driver = SessionDriver(survey).fillPerson().fillGrid("1", "2", "1", "2").complete()
        assertEquals(Position.Finished(Outcome.Completed), driver.session.position)
        val flag = assertNotNull(driver.session.speedFlag())
        assertEquals(Flag.TOO_FAST, flag.id)
    }

    @Test
    fun interviewAboveTheMinimumIsNotFlagged() {
        val survey = Fixtures.survey.copy(settings = Fixtures.survey.settings.copy(minDurationSeconds = 30))
        val driver = SessionDriver(survey).fillPerson().fillGrid("1", "2", "1", "2").complete()
        assertNull(driver.session.speedFlag())
    }

    @Test
    fun speedFlagNeedsACompletedInterview() {
        assertNull(SessionDriver().session.speedFlag())
    }

    @Test
    fun tooFastBoundaryAndFormatting() {
        val survey = Fixtures.survey
        assertNull(BuiltInChecks.tooFast(survey, 60.seconds))
        assertNotNull(BuiltInChecks.tooFast(survey, 59.seconds))
        assertNull(
            BuiltInChecks.tooFast(survey.copy(settings = survey.settings.copy(minDurationSeconds = 0)), 1.seconds)
        )
        assertEquals("45 s", BuiltInChecks.formatDuration(45.seconds))
        assertEquals("2 min 5 s", BuiltInChecks.formatDuration(125.seconds))
    }
}
