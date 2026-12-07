package dev.fieldnote.data

import dev.fieldnote.engine.FieldnoteJson
import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.record.RecordOrigin
import dev.fieldnote.engine.record.ResponseRecord
import dev.fieldnote.engine.record.ResponseRecords
import dev.fieldnote.engine.record.Source
import dev.fieldnote.engine.session.SessionMode
import dev.fieldnote.engine.session.SurveySession
import dev.fieldnote.engine.templates.SurveyTemplates
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** A clock tests can move forward. */
class TestClock(var now: Instant = Instant.fromEpochSeconds(1_800_000_000)) : Clock {
    override fun now(): Instant = now

    fun advance(by: Duration) {
        now += by
    }
}

object TestData {
    val survey: Survey = SurveyTemplates.sample()

    private val answers: List<Pair<String, Answer>> = listOf(
        "consent" to Answer.Selected("yes"),
        "respondent_id" to Answer.Text("H-1"),
        "age" to Answer.Whole(15),
        "gender" to Answer.Selected("female"),
        "marital_status" to Answer.Selected("married_20y"),
        "household_size" to Answer.Whole(5),
        "children_under_5" to Answer.Whole(1),
        "water_source" to Answer.Selected("piped"),
        "owns_phone" to Answer.Selected("no"),
        "sat_water" to Answer.Selected("3"),
        "sat_health" to Answer.Selected("4"),
        "sat_school" to Answer.Selected("2"),
        "sat_roads" to Answer.Selected("5"),
    )

    /** Completes the sample survey, confirming the age/marriage contradiction. */
    fun completedRecord(
        survey: Survey = this.survey,
        deviceId: String,
        source: Source = Source.Enumerator,
        respondentId: String = "H-1",
        clock: TestClock = TestClock(),
    ): ResponseRecord {
        val mode = if (source == Source.Self) SessionMode.SelfFill else SessionMode.Enumerator
        var session = SurveySession.start(survey, mode, clock.now)
        for ((id, answer) in answers) {
            session = session.answer(id, if (id == "respondent_id") Answer.Text(respondentId) else answer)
        }
        if (mode == SessionMode.Enumerator) {
            session = session.confirm("age_vs_marriage", "Verified with the respondent's ID card")
        }
        repeat(survey.questions.size) {
            clock.advance(20.seconds)
            session = session.next(clock.now)
        }
        clock.advance(5.seconds)
        session = session.complete(clock.now)
        val origin = RecordOrigin(deviceId, if (source == Source.Self) "Self-fill" else "Ama", source)
        return requireNotNull(
            ResponseRecords.fromSession(session, dev.fieldnote.engine.Ids.newId(), origin, clock.now)
        ) {
            "not finished: ${session.position} ${session.reviewIssues}"
        }
    }

    fun json(survey: Survey) = FieldnoteJson.encodeToString(Survey.serializer(), survey)
}
