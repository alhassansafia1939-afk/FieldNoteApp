package dev.fieldnote.data.hub

import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.record.FlagReview
import dev.fieldnote.engine.record.RecordedFlag
import dev.fieldnote.engine.record.ResponseRecord
import dev.fieldnote.engine.record.ResponseRecords
import dev.fieldnote.engine.record.Source
import dev.fieldnote.engine.session.Outcome
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Per-enumerator progress. */
public data class CollectorStats(
    val collector: String,
    val completed: Int,
    val refused: Int,
    val flagged: Int,
    val lastAt: Instant,
)

/** Number of interviews finished on one day. */
public data class DayCount(val day: LocalDate, val count: Int)

/** One flag on one response, with the researcher's review if there is one. */
public data class FlagRow(
    val responseId: String,
    val respondent: String,
    val collector: String,
    val source: Source,
    val completedAt: Instant,
    val flag: RecordedFlag,
    val review: FlagReview?,
)

/** How the answers to one question are distributed. */
public sealed interface Distribution {
    /** The question's id. */
    public val questionId: String

    /** The question's text. */
    public val label: String

    /** Counts per choice, in choice order. */
    public data class Choices(
        override val questionId: String,
        override val label: String,
        val counts: List<Pair<String, Int>>,
        val answered: Int,
    ) : Distribution

    /** Summary of a numeric question. */
    public data class Numbers(
        override val questionId: String,
        override val label: String,
        val answered: Int,
        val min: Double,
        val median: Double,
        val max: Double,
    ) : Distribution
}

/**
 * Everything the dashboard shows for one survey, computed from the latest revision of each
 * response. A pure function of its inputs, so it is shared and unit-tested.
 */
public data class DashboardStats(
    val completed: Int,
    val refused: Int,
    val target: Int,
    val flaggedResponses: Int,
    val selfFilled: Int,
    val collectors: List<CollectorStats>,
    val perDay: List<DayCount>,
    val flags: List<FlagRow>,
    val distributions: List<Distribution>,
) {
    public companion object {
        /** Computes the statistics of [survey] from all stored [records] and [reviews]. */
        public fun compute(
            survey: Survey,
            records: List<ResponseRecord>,
            reviews: List<FlagReview>,
            zone: TimeZone = TimeZone.currentSystemDefault(),
        ): DashboardStats {
            val latest = ResponseRecords.latestRevisions(records.filter { it.surveyId == survey.id })
            val completed = latest.filter { it.outcome == Outcome.Completed }
            val reviewByKey = reviews.associateBy { it.responseId to it.ruleId }
            val respondentQuestion = survey.settings.respondentIdQuestion
            return DashboardStats(
                completed = completed.size,
                refused = latest.size - completed.size,
                target = survey.settings.targetResponses,
                flaggedResponses = completed.count { it.flags.isNotEmpty() },
                selfFilled = completed.count { it.source == Source.Self },
                collectors = latest.groupBy { it.collector }.map { (collector, items) ->
                    CollectorStats(
                        collector = collector,
                        completed = items.count { it.outcome == Outcome.Completed },
                        refused = items.count { it.outcome == Outcome.Refused },
                        flagged = items.count { it.flags.isNotEmpty() },
                        lastAt = items.maxOf { it.completedAt },
                    )
                }.sortedByDescending { it.completed },
                perDay = completed.groupBy { it.completedAt.toLocalDateTime(zone).date }
                    .map { (day, items) -> DayCount(day, items.size) }
                    .sortedBy { it.day },
                flags = completed.flatMap { record ->
                    val respondent = respondentQuestion?.let { (record.answers[it] as? Answer.Text)?.value }.orEmpty()
                    record.flags.map { flag ->
                        FlagRow(
                            responseId = record.responseId,
                            respondent = respondent,
                            collector = record.collector,
                            source = record.source,
                            completedAt = record.completedAt,
                            flag = flag,
                            review = reviewByKey[record.responseId to flag.ruleId],
                        )
                    }
                }.sortedWith(compareBy<FlagRow> { it.review != null }.thenByDescending { it.completedAt }),
                distributions = distributions(survey, completed),
            )
        }

        private fun distributions(survey: Survey, records: List<ResponseRecord>): List<Distribution> =
            survey.questions.mapNotNull { question ->
                val answers = records.mapNotNull { it.answers[question.id] }
                when {
                    question.type == QuestionType.Consent -> null
                    question.type.isChoice -> {
                        val codes = answers.flatMap { answer ->
                            when (answer) {
                                is Answer.Selected -> listOf(answer.code)
                                is Answer.MultiSelected -> answer.codes
                                else -> emptyList()
                            }
                        }
                        Distribution.Choices(
                            questionId = question.id,
                            label = question.label,
                            counts = question.effectiveChoices.map { choice -> choice.label to codes.count { it == choice.code } },
                            answered = answers.size,
                        )
                    }
                    question.type.isNumeric -> {
                        val numbers = answers.mapNotNull { (it as? Answer.Whole)?.value?.toDouble() ?: (it as? Answer.Decimal)?.value }
                            .sorted()
                        if (numbers.isEmpty()) {
                            null
                        } else {
                            Distribution.Numbers(
                                questionId = question.id,
                                label = question.label,
                                answered = numbers.size,
                                min = numbers.first(),
                                median = median(numbers),
                                max = numbers.last(),
                            )
                        }
                    }
                    else -> null
                }
            }

        private fun median(sorted: List<Double>): Double {
            val middle = sorted.size / 2
            return if (sorted.size % 2 == 1) sorted[middle] else (sorted[middle - 1] + sorted[middle]) / 2
        }
    }
}
