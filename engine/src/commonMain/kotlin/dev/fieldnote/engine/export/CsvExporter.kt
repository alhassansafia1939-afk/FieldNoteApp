package dev.fieldnote.engine.export

import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.Question
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.record.FlagReview
import dev.fieldnote.engine.record.ResponseRecord
import dev.fieldnote.engine.record.ResponseRecords
import dev.fieldnote.engine.session.AnswerFormatter

/** The three files of an export. */
public data class CsvExport(
    val data: String,
    val codebook: String,
    val flags: String,
)

/**
 * Exports responses as analysis-ready CSV for SPSS, R or Excel.
 *
 * - data: one row per interview (latest revision only), one column per variable; a
 *   multiple-choice question becomes one 0/1 column per choice, named `question_choice`.
 * - codebook: one row per data column, with its label, type and choice codes.
 * - flags: one row per flag, with the enumerator's note and the researcher's review.
 *
 * Unanswered and skipped questions are left empty, so they read as missing values.
 */
public object CsvExporter {
    private val metaColumns = listOf(
        "response_id", "revision", "survey_version", "source", "collector", "device_id",
        "outcome", "started_at", "completed_at", "duration_seconds", "flag_count",
    )

    /** Exports the latest revision of every record in [records] that belongs to [survey]. */
    public fun export(
        survey: Survey,
        records: List<ResponseRecord>,
        reviews: List<FlagReview> = emptyList()
    ): CsvExport {
        val latest = ResponseRecords.latestRevisions(records.filter { it.surveyId == survey.id })
        return CsvExport(
            data = data(survey, latest),
            codebook = codebook(survey),
            flags = flags(latest, reviews),
        )
    }

    /** The column names of the data file for [survey], in order. */
    public fun dataColumns(survey: Survey): List<String> = metaColumns + survey.questions.flatMap(::columnsOf)

    private fun columnsOf(question: Question): List<String> =
        if (question.type == QuestionType.MultipleChoice) {
            question.choices.map { "${question.id}_${it.code}" }
        } else {
            listOf(question.id)
        }

    private fun data(survey: Survey, records: List<ResponseRecord>): String {
        val rows = records.map { record ->
            val meta = listOf(
                record.responseId,
                record.revision.toString(),
                record.surveyVersion.toString(),
                record.source.name.lowercase(),
                record.collector,
                record.deviceId,
                record.outcome.name.lowercase(),
                record.startedAt.toString(),
                record.completedAt.toString(),
                record.durationSeconds.toString(),
                record.flags.size.toString(),
            )
            meta + survey.questions.flatMap { valuesOf(it, record.answers[it.id]) }
        }
        return Csv.document(dataColumns(survey), rows)
    }

    private fun valuesOf(question: Question, answer: Answer?): List<String> {
        if (question.type == QuestionType.MultipleChoice) {
            val selected = (answer as? Answer.MultiSelected)?.codes ?: return question.choices.map { "" }
            return question.choices.map { if (it.code in selected) "1" else "0" }
        }
        val value = when (answer) {
            null -> ""
            is Answer.Selected -> answer.code
            is Answer.Whole -> answer.value.toString()
            is Answer.Decimal -> AnswerFormatter.formatNumber(answer.value)
            is Answer.Text -> answer.value
            is Answer.Day -> answer.value.toString()
            is Answer.MultiSelected -> answer.codes.joinToString(" ")
        }
        return listOf(value)
    }

    private fun codebook(survey: Survey): String {
        val header = listOf(
            "column",
            "question_id",
            "label",
            "type",
            "choices",
            "required",
            "relevant_if",
            "constraint"
        )
        val rows = survey.questions.flatMap { question ->
            val common = listOf(
                question.required.toString(),
                question.relevantIf.orEmpty(),
                question.constraint.orEmpty()
            )
            if (question.type == QuestionType.MultipleChoice) {
                question.choices.map { choice ->
                    listOf(
                        "${question.id}_${choice.code}",
                        question.id,
                        "${question.label}: ${choice.label}",
                        "multiple_choice (1 = selected, 0 = not selected)",
                        "1=selected | 0=not selected",
                    ) + common
                }
            } else {
                val choices = question.effectiveChoices.joinToString(" | ") { "${it.code}=${it.label}" }
                listOf(listOf(question.id, question.id, question.label, typeName(question.type), choices) + common)
            }
        }
        return Csv.document(header, rows)
    }

    private fun flags(records: List<ResponseRecord>, reviews: List<FlagReview>): String {
        val header = listOf(
            "response_id", "revision", "collector", "source", "rule_id", "severity", "message",
            "questions", "confirmed_in_field", "field_note", "review_decision", "review_note",
        )
        val reviewByKey = reviews.associateBy { it.responseId to it.ruleId }
        val rows = records.flatMap { record ->
            record.flags.map { flag ->
                val review = reviewByKey[record.responseId to flag.ruleId]
                listOf(
                    record.responseId,
                    record.revision.toString(),
                    record.collector,
                    record.source.name.lowercase(),
                    flag.ruleId,
                    flag.severity.name.lowercase(),
                    flag.message,
                    flag.questionIds.joinToString(" "),
                    flag.confirmed.toString(),
                    flag.note.orEmpty(),
                    review?.decision?.code.orEmpty(),
                    review?.note.orEmpty(),
                )
            }
        }
        return Csv.document(header, rows)
    }

    private fun typeName(type: QuestionType): String = when (type) {
        QuestionType.SingleChoice -> "single_choice"
        QuestionType.MultipleChoice -> "multiple_choice"
        QuestionType.Integer -> "integer"
        QuestionType.Decimal -> "decimal"
        QuestionType.ShortText -> "short_text"
        QuestionType.LongText -> "long_text"
        QuestionType.Date -> "date (YYYY-MM-DD)"
        QuestionType.YesNo -> "yes_no"
        QuestionType.Consent -> "consent"
    }
}
