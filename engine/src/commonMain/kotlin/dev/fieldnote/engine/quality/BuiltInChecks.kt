package dev.fieldnote.engine.quality

import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.Question
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Severity
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.session.AnswerFormatter
import dev.fieldnote.engine.session.Flag
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Quality checks every survey gets without writing a rule: rushed interviews, duplicate
 * respondent ids and straight-lining in grids.
 */
public object BuiltInChecks {
    /** Flags an interview that took less than the survey's minimum duration. */
    public fun tooFast(survey: Survey, duration: Duration): Flag? {
        val minimum = survey.settings.minDurationSeconds.seconds
        if (minimum <= Duration.ZERO || duration >= minimum) return null
        return Flag(
            id = Flag.TOO_FAST,
            severity = Severity.Warning,
            message = "Interview took ${formatDuration(duration)}, under the expected minimum of " +
                "${formatDuration(minimum)}. It may have been rushed.",
            questionIds = emptyList(),
            anchorQuestionId = null,
        )
    }

    /** Flags a respondent id already used on this device. */
    public fun duplicateRespondent(survey: Survey, answers: Map<String, Answer>, knownIds: Set<String>): List<Flag> {
        val questionId = survey.settings.respondentIdQuestion ?: return emptyList()
        val question = survey.question(questionId) ?: return emptyList()
        val value = AnswerFormatter.display(question, answers[questionId]).trim()
        if (value.isEmpty() || knownIds.none { it.equals(value, ignoreCase = true) }) return emptyList()
        return listOf(
            Flag(
                id = Flag.DUPLICATE_ID,
                severity = Severity.Warning,
                message = "Respondent ID $value was already used in another interview on this device.",
                questionIds = listOf(questionId),
                anchorQuestionId = questionId,
            ),
        )
    }

    /**
     * Flags grids where every answer is the same choice. A grid is the set of single-choice
     * questions sharing [Question.grid]; it is checked once all its relevant questions are answered.
     */
    public fun straightLining(survey: Survey, relevant: List<Question>, answers: Map<String, Answer>): List<Flag> =
        relevant
            .filter { it.grid != null && it.type == QuestionType.SingleChoice }
            .groupBy { it.grid.orEmpty() }
            .mapNotNull { (grid, questions) ->
                val codes = questions.map { (answers[it.id] as? Answer.Selected)?.code }
                val complete = codes.none { it == null }
                val minimum = survey.settings.straightLiningMinItems
                if (!complete || questions.size < minimum || codes.toSet().size != 1) return@mapNotNull null
                val label = questions.first().choiceLabel(codes.first().orEmpty())
                Flag(
                    id = Flag.STRAIGHT_LINE_PREFIX + grid,
                    severity = Severity.Warning,
                    message = "All ${questions.size} questions in this group were answered \"$label\". " +
                        "Check the respondent understood each question.",
                    questionIds = questions.map { it.id },
                    anchorQuestionId = questions.last().id,
                )
            }

    /** Formats a duration as "1 min 5 s" or "45 s". */
    public fun formatDuration(duration: Duration): String {
        val totalSeconds = duration.inWholeSeconds
        val minutes = totalSeconds / SECONDS_PER_MINUTE
        val seconds = totalSeconds % SECONDS_PER_MINUTE
        return if (minutes == 0L) "$seconds s" else "$minutes min $seconds s"
    }

    private const val SECONDS_PER_MINUTE = 60
}
