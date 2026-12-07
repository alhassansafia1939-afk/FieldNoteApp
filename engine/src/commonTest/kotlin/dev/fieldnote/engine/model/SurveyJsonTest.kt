package dev.fieldnote.engine.model

import dev.fieldnote.engine.FieldnoteJson
import dev.fieldnote.engine.Fixtures
import dev.fieldnote.engine.record.RecordedFlag
import dev.fieldnote.engine.record.ResponseRecord
import dev.fieldnote.engine.record.Source
import dev.fieldnote.engine.session.Outcome
import dev.fieldnote.engine.templates.SurveyTemplate
import dev.fieldnote.engine.templates.SurveyTemplates
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SurveyJsonTest {
    @Test
    fun surveysRoundTrip() {
        val surveys = SurveyTemplate.entries.map { SurveyTemplates.create(it, it.name.lowercase()) } + Fixtures.survey
        surveys.forEach { survey ->
            val json = FieldnoteJson.encodeToString(Survey.serializer(), survey)
            assertEquals(survey, FieldnoteJson.decodeFromString(Survey.serializer(), json))
        }
    }

    @Test
    fun usesReadableTypeNames() {
        val json = FieldnoteJson.encodeToString(Survey.serializer(), Fixtures.survey)
        assertTrue("\"type\":\"single_choice\"" in json)
        assertTrue("\"severity\":\"error\"" in json)
    }

    @Test
    fun ignoresUnknownFieldsFromNewerVersions() {
        val json = """{"id":"s","title":"T","future":1,"sections":[{"id":"a","title":"A","questions":[
            {"id":"q","type":"integer","label":"Q","newField":true}]}]}"""
        val survey = FieldnoteJson.decodeFromString(Survey.serializer(), json)
        assertEquals(QuestionType.Integer, survey.questions.single().type)
        assertTrue(survey.questions.single().required)
    }

    @Test
    fun answersAndRecordsRoundTrip() {
        val record = ResponseRecord(
            id = "id",
            responseId = "id",
            surveyId = "s",
            surveyVersion = 2,
            deviceId = "d",
            collector = "Ama",
            source = Source.Self,
            outcome = Outcome.Completed,
            startedAt = Fixtures.at(0),
            completedAt = Fixtures.at(100),
            durationSeconds = 100,
            answers = mapOf(
                "t" to Answer.Text("hi"),
                "w" to Answer.Whole(3),
                "d" to Answer.Decimal(2.5),
                "s" to Answer.Selected("a"),
                "m" to Answer.MultiSelected(listOf("a", "b")),
                "day" to Answer.Day(LocalDate(2026, 12, 7)),
            ),
            flags = listOf(RecordedFlag("r", Severity.Warning, "m", listOf("t"), confirmed = true, note = "n")),
            questionSeconds = mapOf("t" to 4),
        )
        val json = FieldnoteJson.encodeToString(ResponseRecord.serializer(), record)
        assertEquals(record, FieldnoteJson.decodeFromString(ResponseRecord.serializer(), json))
        assertTrue("\"type\":\"date\",\"value\":\"2026-12-07\"" in json)
    }
}
