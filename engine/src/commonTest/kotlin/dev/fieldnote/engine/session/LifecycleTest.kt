package dev.fieldnote.engine.session

import dev.fieldnote.engine.FieldnoteJson
import dev.fieldnote.engine.Fixtures
import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.Question
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class LifecycleTest {
    @Test
    fun decliningConsentEndsTheInterviewAndKeepsOnlyTheRefusal() {
        val driver = SessionDriver().answerAndNext(Fixtures.no)
        assertEquals(Position.Finished(Outcome.Refused), driver.session.position)
        assertEquals(mapOf("consent" to Answer.Selected(Question.NO)), driver.session.answers)
    }

    @Test
    fun declineDiscardsEarlierAnswers() {
        val driver = SessionDriver().answerFor("age", Fixtures.whole(30))
        val declined = driver.session.decline(Fixtures.at(5))
        assertEquals(setOf("consent"), declined.answers.keys)
        assertTrue(declined.isFinished)
    }

    @Test
    fun completingFinishesTheInterview() {
        val driver = SessionDriver().fillPerson().fillGrid("1", "2", "1", "2").complete()
        assertTrue(driver.session.isFinished)
        assertEquals(driver.now(), driver.session.finishedAt)
        assertFalse(driver.session.canGoBack)
    }

    @Test
    fun finishedSessionsIgnoreFurtherActions() {
        val finished = SessionDriver().answerAndNext(Fixtures.no).session
        val now = Fixtures.at(500)
        assertEquals(finished.position, finished.next(now).position)
        assertEquals(finished.position, finished.back(now).position)
        assertEquals(finished.answers, finished.answer("age", Fixtures.whole(3)).answers)
    }

    @Test
    fun timeIsRecordedPerQuestion() {
        val driver = SessionDriver().answerAndNext(Fixtures.yes).answerAndNext(Answer.Text("R-1"))
        val timings = driver.session.questionTimings(driver.now())
        assertEquals(10_000L, timings["consent"])
        assertEquals(10_000L, timings["respondent_id"])
        assertEquals(20.seconds, driver.session.activeDuration(driver.now()))
    }

    @Test
    fun pausedTimeIsNotCounted() {
        val start = SurveySession.start(Fixtures.survey, SessionMode.Enumerator, Fixtures.at(0))
        val paused = start.pause(Fixtures.at(30))
        val resumed = paused.resume(Fixtures.at(3_600))
        assertEquals(40.seconds, resumed.activeDuration(Fixtures.at(3_610)))
    }

    @Test
    fun snapshotRoundTripsThroughJson() {
        val driver = SessionDriver().fillPerson().answerFor("age", Fixtures.whole(15))
        driver.goTo("marital").confirm("age_marriage", "Confirmed with respondent")
        val snapshot = driver.session.snapshot(driver.now())
        val json = FieldnoteJson.encodeToString(SessionSnapshot.serializer(), snapshot)
        val decoded = FieldnoteJson.decodeFromString(SessionSnapshot.serializer(), json)
        assertEquals(snapshot, decoded)

        val restored = SurveySession.restore(Fixtures.survey, decoded).resume(Fixtures.at(1_000))
        assertEquals(driver.session.position, restored.position)
        assertEquals(driver.session.answers, restored.answers)
        assertEquals(driver.session.history, restored.history)
        assertTrue(restored.isConfirmed(restored.flags.single()))
        assertEquals(driver.session.activeDuration(driver.now()), restored.activeDuration(Fixtures.at(1_000)))
    }

    @Test
    fun restoreDropsAnswersToRemovedQuestions() {
        val snapshot = SessionDriver().fillPerson().session.snapshot(Fixtures.at(0))
        val smaller = Fixtures.survey.copy(sections = Fixtures.survey.sections.take(2))
        val restored = SurveySession.restore(smaller, snapshot.copy(currentQuestionId = "g1"))
        assertEquals(Position.Asking("consent"), restored.position)
        assertTrue(restored.answers.keys.none { it.startsWith("g") })
    }

    @Test
    fun editingStartsFromExistingAnswers() {
        val original = SessionDriver().fillPerson().fillGrid("1", "2", "1", "2").complete().session
        val edit = SurveySession.start(
            Fixtures.survey,
            SessionMode.Enumerator,
            Fixtures.at(0),
            answers = original.answers
        )
        assertEquals(Position.Asking("consent"), edit.position)
        assertEquals(original.answers, edit.answers)
    }

    @Test
    fun emptySurveyStartsOnReview() {
        val empty = Fixtures.survey.copy(sections = emptyList(), qualityRules = emptyList())
        val session = SurveySession.start(empty, SessionMode.SelfFill, Fixtures.at(0))
        assertEquals(Position.Review, session.position)
        assertTrue(session.canComplete)
    }
}
