package dev.fieldnote.desktop

import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.session.SessionMode
import dev.fieldnote.engine.session.SurveySession
import dev.fieldnote.engine.templates.SurveyTemplates
import dev.fieldnote.ui.interview.InterviewScreen
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Instant

class InterviewScreenshotsTest {
    private val start = Instant.fromEpochSeconds(1_800_000_000)
    private val survey = SurveyTemplates.sample()

    private fun phone(name: String, session: SurveySession) =
        ScreenshotRenderer.render(name, width = 400, height = 820) { InterviewScreen(session, onAction = {}) }

    @Test
    fun consentScreen() {
        assertTrue(phone("phone-consent", SurveySession.start(survey, SessionMode.Enumerator, start)).length() > 0)
    }

    @Test
    fun contradictionFlag() {
        var session = SurveySession.start(survey, SessionMode.Enumerator, start)
            .answer("consent", Answer.Selected("yes")).next(start)
            .answer("respondent_id", Answer.Text("H-014")).next(start)
            .answer("age", Answer.Whole(15)).next(start)
            .answer("gender", Answer.Selected("female")).next(start)
        session = session.answer("marital_status", Answer.Selected("married_20y"))
        assertTrue(session.currentFlags.isNotEmpty())
        phone("phone-flag", session)
    }

    @Test
    fun choiceQuestion() {
        val session = SurveySession.start(survey, SessionMode.Enumerator, start)
            .answer("consent", Answer.Selected("yes")).next(start)
            .answer("respondent_id", Answer.Text("H-014")).next(start)
            .answer("age", Answer.Whole(34)).next(start)
            .answer("gender", Answer.Selected("female")).next(start)
            .answer("marital_status", Answer.Selected("married_5_19")).next(start)
            .answer("household_size", Answer.Whole(6)).next(start)
            .answer("children_under_5", Answer.Whole(2)).next(start)
            .answer("water_source", Answer.Selected("borehole"))
        phone("phone-choice", session)
    }

    @Test
    fun validationError() {
        val session = SurveySession.start(survey, SessionMode.Enumerator, start)
            .answer("consent", Answer.Selected("yes")).next(start)
            .answer("respondent_id", Answer.Text("H-014")).next(start)
            .answer("age", Answer.Whole(150))
        phone("phone-validation", session)
    }
}
