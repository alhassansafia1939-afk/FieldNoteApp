package dev.fieldnote.engine.export

import dev.fieldnote.engine.Fixtures
import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.Severity
import dev.fieldnote.engine.record.FlagReview
import dev.fieldnote.engine.record.RecordedFlag
import dev.fieldnote.engine.record.ResponseRecord
import dev.fieldnote.engine.record.ReviewDecision
import dev.fieldnote.engine.record.Source
import dev.fieldnote.engine.session.Outcome
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CsvExporterTest {
    private fun record(
        id: String,
        revision: Int = 1,
        responseId: String = id,
        answers: Map<String, Answer>
    ) = ResponseRecord(
        id = id,
        responseId = responseId,
        revision = revision,
        surveyId = "test",
        surveyVersion = 1,
        deviceId = "phone-1",
        collector = "Ama",
        source = Source.Enumerator,
        outcome = Outcome.Completed,
        startedAt = Fixtures.at(0),
        completedAt = Fixtures.at(300 + revision.toLong()),
        durationSeconds = 300,
        answers = answers,
    )

    private val full = mapOf(
        "consent" to Fixtures.yes,
        "respondent_id" to Answer.Text("R-1, \"north\""),
        "age" to Fixtures.whole(40),
        "marital" to Fixtures.choice("never"),
        "owns_phone" to Fixtures.yes,
        "phone_types" to Answer.MultiSelected(listOf("smart")),
        "household" to Fixtures.whole(4),
    )

    private fun lines(text: String) = text.removePrefix(Csv.BYTE_ORDER_MARK).split("\r\n").filter { it.isNotEmpty() }

    @Test
    fun multipleChoiceBecomesOneBinaryColumnPerChoice() {
        val columns = CsvExporter.dataColumns(Fixtures.survey)
        assertTrue("phone_types_basic" in columns)
        assertTrue("phone_types_smart" in columns)
        assertTrue("phone_types" !in columns)
    }

    @Test
    fun writesOneRowPerResponseWithEscapedValues() {
        val export = CsvExporter.export(Fixtures.survey, listOf(record("r1", answers = full)))
        val rows = lines(export.data)
        assertEquals(2, rows.size)
        val header = rows[0].split(",")
        assertEquals("response_id", header.first())
        val row = rows[1]
        assertTrue(row.startsWith("r1,1,1,enumerator,Ama,phone-1,completed,"))
        assertTrue(",\"R-1, \"\"north\"\"\",40,never,yes,0,1,4,," in row, row)
    }

    @Test
    fun skippedMultipleChoiceLeavesEmptyCells() {
        val answers = full - "phone_types" + ("owns_phone" to Fixtures.no)
        val row = lines(CsvExporter.export(Fixtures.survey, listOf(record("r1", answers = answers))).data)[1]
        assertTrue(",no,,,4," in row, row)
    }

    @Test
    fun onlyTheLatestRevisionIsExported() {
        val records = listOf(
            record("v1", 1, "r1", full),
            record("v2", 2, "r1", full + ("age" to Fixtures.whole(41))),
        )
        val rows = lines(CsvExporter.export(Fixtures.survey, records).data)
        assertEquals(2, rows.size)
        assertTrue(rows[1].startsWith("r1,2,"))
        assertTrue(",41," in rows[1])
    }

    @Test
    fun recordsOfOtherSurveysAreIgnored() {
        val other = record("x", answers = full).copy(surveyId = "other")
        assertEquals(1, lines(CsvExporter.export(Fixtures.survey, listOf(other)).data).size)
    }

    @Test
    fun codebookDescribesEveryColumn() {
        val codebook = lines(CsvExporter.export(Fixtures.survey, emptyList()).codebook)
        val questionColumns = CsvExporter.dataColumns(Fixtures.survey).size - 11
        assertEquals(questionColumns + 1, codebook.size)
        assertTrue(
            codebook.any {
                it.startsWith(
                    "marital,marital,Marital status,single_choice,never=Never married | married_20y=Married 20+ years,"
                )
            }
        )
        assertTrue(codebook.any { it.startsWith("phone_types_smart,phone_types,Phone types: Smartphone,") })
        assertTrue(codebook.any { it.startsWith("owns_phone,owns_phone,Owns a phone?,yes_no,yes=Yes | no=No,") })
    }

    @Test
    fun flagsFileIncludesNotesAndReviews() {
        val flagged = record("r1", answers = full).copy(
            flags = listOf(
                RecordedFlag("age_marriage", Severity.Error, "Age is 15", listOf("age", "marital"), true, "Verified")
            ),
        )
        val review = FlagReview("r1", "age_marriage", ReviewDecision.FollowUp, "Call back", Fixtures.at(1))
        val rows = lines(CsvExporter.export(Fixtures.survey, listOf(flagged), listOf(review)).flags)
        assertEquals(2, rows.size)
        assertEquals(
            "r1,1,Ama,enumerator,age_marriage,error,Age is 15,age marital,true,Verified,follow_up,Call back",
            rows[1]
        )
    }
}
