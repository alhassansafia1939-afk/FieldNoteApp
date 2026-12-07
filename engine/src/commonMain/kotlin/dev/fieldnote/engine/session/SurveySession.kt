package dev.fieldnote.engine.session

import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.Question
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.model.isBlank
import dev.fieldnote.engine.quality.BuiltInChecks
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/**
 * One interview, as an immutable state machine.
 *
 * Every action returns a new session, which makes the interview easy to test, to render with
 * unidirectional data flow and to save as a draft at any moment. Time is always passed in, so
 * the engine never reads a clock itself.
 *
 * Navigation follows skip logic in both directions; answers are validated live; quality flags
 * are attached to the question that triggered them and must be corrected or confirmed with a
 * note before the enumerator can move on.
 */
// The private constructor carries the whole immutable state; callers use start() and restore().
@Suppress("TooManyFunctions", "LongParameterList")
public class SurveySession private constructor(
    public val survey: Survey,
    private val evaluator: SurveyEvaluator,
    public val mode: SessionMode,
    public val answers: Map<String, Answer>,
    public val position: Position,
    public val history: List<String>,
    public val confirmations: Map<String, String>,
    public val startedAt: Instant,
    public val finishedAt: Instant?,
    private val enteredAt: Instant?,
    private val questionMillis: Map<String, Long>,
    public val showRequiredErrors: Boolean,
    public val knownRespondentIds: Set<String>,
) {
    /** The current evaluation of all answers: relevance, problems and flags. */
    public val evaluation: SurveyEvaluator.Evaluation by lazy { evaluator.evaluate(answers, knownRespondentIds) }

    /** The question on screen, or `null` on the review and finished screens. */
    public val currentQuestion: Question?
        get() = (position as? Position.Asking)?.let { survey.question(it.questionId) }

    /** Questions that apply given the answers so far, in interview order. */
    public val relevantQuestions: List<Question> get() = evaluation.relevantQuestions

    /** True once the interview has been completed or refused. */
    public val isFinished: Boolean get() = position is Position.Finished

    /** Share of the relevant questions already behind, from 0 to 1. */
    public val progress: Float
        get() {
            val current = currentQuestion ?: return 1f
            val index = relevantQuestions.indexOfFirst { it.id == current.id }.coerceAtLeast(0)
            return index.toFloat() / relevantQuestions.size.coerceAtLeast(1)
        }

    /** The validation problem to show under the current question, if any. */
    public val currentProblem: SurveyEvaluator.Problem?
        get() {
            val problem = currentQuestion?.let { evaluation.problems[it.id] } ?: return null
            return if (problem.isMissing && !showRequiredErrors) null else problem
        }

    /** Every quality flag that currently fires, whether or not it is shown in this [mode]. */
    public val flags: List<Flag> get() = evaluation.flags

    /** Flags to show on the current question's screen; always empty for self-fill. */
    public val currentFlags: List<Flag>
        get() {
            val current = currentQuestion ?: return emptyList()
            if (mode == SessionMode.SelfFill) return emptyList()
            return flags.filter { it.anchorQuestionId == current.id }
        }

    /** Flags the enumerator has neither corrected nor confirmed; always empty for self-fill. */
    public val unresolvedFlags: List<Flag>
        get() = if (mode == SessionMode.SelfFill) emptyList() else flags.filterNot { isConfirmed(it) }

    /** True when the enumerator has confirmed [flag] as correct. */
    public fun isConfirmed(flag: Flag): Boolean = flag.id in confirmations

    /** The note given when [flag] was confirmed, if any. */
    public fun confirmationNote(flag: Flag): String? = confirmations[flag.id]

    /** True when there is a previous question to go back to. */
    public val canGoBack: Boolean
        get() = position !is Position.Finished && history.any { id -> relevantQuestions.any { it.id == id } }

    /** Everything that must be fixed before the interview can be completed. */
    public val reviewIssues: List<ReviewIssue>
        get() = relevantQuestions.mapNotNull { question ->
            evaluation.problems[question.id]?.let { ReviewIssue.Unanswered(question.id, it.message) }
        } + unresolvedFlags.map { ReviewIssue.UnresolvedFlag(it) }

    /** True when the interview is on the review screen and nothing blocks completing it. */
    public val canComplete: Boolean get() = position == Position.Review && reviewIssues.isEmpty()

    /** Returns the answer to the question with [questionId], if any. */
    public fun answerOf(questionId: String): Answer? = answers[questionId]

    /** Active time spent per question, in milliseconds, including the time on the current one. */
    public fun questionTimings(now: Instant): Map<String, Long> = accumulated(now)

    /** Active interview time: paused time between app sessions is not counted. */
    public fun activeDuration(now: Instant): Duration = accumulated(now).values.sum().milliseconds

    /** Sets or clears ([answer] `null`) the answer to [questionId], dropping confirmations it affects. */
    public fun answer(questionId: String, answer: Answer?): SurveySession {
        if (isFinished || survey.question(questionId) == null) return this
        val cleaned = answer?.takeUnless { it.isBlank() }
        val newAnswers = if (cleaned == null) answers - questionId else answers + (questionId to cleaned)
        val affected = flags.filter { questionId in it.questionIds }.map { it.id }.toSet()
        return copy(answers = newAnswers, confirmations = confirmations - affected)
    }

    /**
     * Moves to the next relevant question, or to the review screen after the last one.
     *
     * Stays put and turns on required-answer errors when the current answer is missing or
     * invalid, or when a flag on this question is unresolved. Declining consent ends the interview.
     */
    public fun next(now: Instant): SurveySession {
        val current = currentQuestion ?: return this
        val blocked = evaluation.problems[current.id] != null || currentFlags.any { !isConfirmed(it) }
        if (blocked) return copy(showRequiredErrors = true)
        if (current.type == QuestionType.Consent && consentDeclined(current)) return decline(now)
        val nextQuestion = questionAfter(current)
        val nextPosition = nextQuestion?.let { Position.Asking(it.id) } ?: Position.Review
        return moveTo(nextPosition, history + current.id, now)
    }

    /** Goes back to the previous relevant question, skipping any that no longer apply. */
    public fun back(now: Instant): SurveySession {
        if (isFinished) return this
        val relevantIds = relevantQuestions.map { it.id }.toSet()
        val remaining = history.dropLastWhile { it !in relevantIds }
        val previous = remaining.lastOrNull() ?: return this
        return moveTo(Position.Asking(previous), remaining.dropLast(1), now)
    }

    /** Jumps to a relevant question, for example to correct an answer involved in a flag. */
    public fun goTo(questionId: String, now: Instant): SurveySession {
        if (isFinished || relevantQuestions.none { it.id == questionId }) return this
        val targetOrder = orderOf(questionId)
        val earlier = history.filter { orderOf(it) < targetOrder }
        return moveTo(Position.Asking(questionId), earlier, now)
    }

    /** Confirms [flagId] as correct with an explanatory [note] of at least [MIN_NOTE_LENGTH] characters. */
    public fun confirm(flagId: String, note: String): SurveySession {
        val trimmed = note.trim()
        if (trimmed.length < MIN_NOTE_LENGTH || flags.none { it.id == flagId }) return this
        return copy(confirmations = confirmations + (flagId to trimmed))
    }

    /** Completes the interview from the review screen when nothing blocks it. */
    public fun complete(now: Instant): SurveySession {
        if (!canComplete) return copy(showRequiredErrors = true)
        return finish(Outcome.Completed, answers, now)
    }

    /** Ends the interview because the respondent declined consent, keeping only the refusal. */
    public fun decline(now: Instant): SurveySession {
        val consent = survey.questions.firstOrNull { it.type == QuestionType.Consent }
        val refusal = consent?.let { mapOf(it.id to Answer.Selected(Question.NO)) } ?: emptyMap()
        return finish(Outcome.Refused, refusal, now)
    }

    /** Stops the clock, for example when the app goes to the background. */
    public fun pause(now: Instant): SurveySession = copy(questionMillis = accumulated(now), enteredAt = null)

    /** Restarts the clock after [pause]. */
    public fun resume(now: Instant): SurveySession =
        if (isFinished || enteredAt != null) this else copy(enteredAt = now)

    /** Returns the built-in "too fast" flag for a completed interview, if it applies. */
    public fun speedFlag(): Flag? {
        if (position != Position.Finished(Outcome.Completed)) return null
        return BuiltInChecks.tooFast(survey, questionMillis.values.sum().milliseconds)
    }

    /** Captures this session so it can be restored with [restore]. */
    public fun snapshot(now: Instant): SessionSnapshot = SessionSnapshot(
        surveyId = survey.id,
        surveyVersion = survey.version,
        mode = mode,
        answers = answers,
        currentQuestionId = currentQuestion?.id,
        atReview = position == Position.Review,
        outcome = (position as? Position.Finished)?.outcome,
        history = history,
        confirmations = confirmations,
        startedAt = startedAt,
        finishedAt = finishedAt,
        questionMillis = accumulated(now),
        knownRespondentIds = knownRespondentIds,
    )

    private fun consentDeclined(question: Question): Boolean =
        (answers[question.id] as? Answer.Selected)?.code == Question.NO

    private fun questionAfter(current: Question): Question? {
        val currentOrder = orderOf(current.id)
        return relevantQuestions.firstOrNull { orderOf(it.id) > currentOrder }
    }

    private fun orderOf(questionId: String): Int = survey.questions.indexOfFirst { it.id == questionId }

    private fun moveTo(position: Position, history: List<String>, now: Instant): SurveySession = copy(
        position = position,
        history = history,
        questionMillis = accumulated(now),
        enteredAt = now,
        showRequiredErrors = false,
    )

    private fun finish(outcome: Outcome, finalAnswers: Map<String, Answer>, now: Instant): SurveySession = copy(
        answers = finalAnswers,
        position = Position.Finished(outcome),
        questionMillis = accumulated(now),
        enteredAt = null,
        finishedAt = now,
        confirmations = if (outcome == Outcome.Refused) emptyMap() else confirmations,
    )

    private fun accumulated(now: Instant): Map<String, Long> {
        val since = enteredAt ?: return questionMillis
        val key = when (val current = position) {
            is Position.Asking -> current.questionId
            Position.Review -> REVIEW_TIMING_KEY
            is Position.Finished -> return questionMillis
        }
        val elapsed = (now - since).inWholeMilliseconds.coerceAtLeast(0)
        return questionMillis + (key to (questionMillis[key] ?: 0L) + elapsed)
    }

    @Suppress("LongParameterList")
    private fun copy(
        answers: Map<String, Answer> = this.answers,
        position: Position = this.position,
        history: List<String> = this.history,
        confirmations: Map<String, String> = this.confirmations,
        finishedAt: Instant? = this.finishedAt,
        enteredAt: Instant? = this.enteredAt,
        questionMillis: Map<String, Long> = this.questionMillis,
        showRequiredErrors: Boolean = this.showRequiredErrors,
    ): SurveySession = SurveySession(
        survey = survey,
        evaluator = evaluator,
        mode = mode,
        answers = answers,
        position = position,
        history = history,
        confirmations = confirmations,
        startedAt = startedAt,
        finishedAt = finishedAt,
        enteredAt = enteredAt,
        questionMillis = questionMillis,
        showRequiredErrors = showRequiredErrors,
        knownRespondentIds = knownRespondentIds,
    )

    public companion object {
        /** Minimum length of the note required to confirm a flag. */
        public const val MIN_NOTE_LENGTH: Int = 3

        /** Key under which time spent on the review screen is recorded. */
        public const val REVIEW_TIMING_KEY: String = "_review"

        /**
         * Starts a new interview on the first relevant question.
         *
         * @param answers answers to start from, used when editing a completed interview.
         * @param knownRespondentIds respondent ids already used on this device, for the duplicate check.
         */
        public fun start(
            survey: Survey,
            mode: SessionMode,
            now: Instant,
            knownRespondentIds: Set<String> = emptySet(),
            answers: Map<String, Answer> = emptyMap(),
        ): SurveySession {
            val evaluator = SurveyEvaluator(survey)
            val first = evaluator.evaluate(answers, knownRespondentIds).relevantQuestions.firstOrNull()
            return SurveySession(
                survey = survey,
                evaluator = evaluator,
                mode = mode,
                answers = answers,
                position = first?.let { Position.Asking(it.id) } ?: Position.Review,
                history = emptyList(),
                confirmations = emptyMap(),
                startedAt = now,
                finishedAt = null,
                enteredAt = now,
                questionMillis = emptyMap(),
                showRequiredErrors = false,
                knownRespondentIds = knownRespondentIds,
            )
        }

        /** Restores a session saved with [snapshot]; the clock stays paused until [resume]. */
        public fun restore(survey: Survey, snapshot: SessionSnapshot): SurveySession {
            val position = when {
                snapshot.outcome != null -> Position.Finished(snapshot.outcome)
                snapshot.atReview -> Position.Review
                snapshot.currentQuestionId != null && survey.question(snapshot.currentQuestionId) != null ->
                    Position.Asking(snapshot.currentQuestionId)
                else -> survey.questions.firstOrNull()?.let { Position.Asking(it.id) } ?: Position.Review
            }
            return SurveySession(
                survey = survey,
                evaluator = SurveyEvaluator(survey),
                mode = snapshot.mode,
                answers = snapshot.answers.filterKeys { survey.question(it) != null },
                position = position,
                history = snapshot.history.filter { survey.question(it) != null },
                confirmations = snapshot.confirmations,
                startedAt = snapshot.startedAt,
                finishedAt = snapshot.finishedAt,
                enteredAt = null,
                questionMillis = snapshot.questionMillis,
                showRequiredErrors = false,
                knownRespondentIds = snapshot.knownRespondentIds,
            )
        }
    }
}
