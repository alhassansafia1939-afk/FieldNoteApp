package dev.fieldnote.engine.session

import dev.fieldnote.engine.expr.EvaluationContext
import dev.fieldnote.engine.expr.Evaluator
import dev.fieldnote.engine.expr.Value
import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.Question
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.model.isBlank
import dev.fieldnote.engine.quality.BuiltInChecks
import dev.fieldnote.engine.quality.MessageTemplate

/**
 * Evaluates a set of answers against a survey: which questions apply, which answers are
 * invalid, and which quality flags fire.
 *
 * It is a pure function of its inputs, used live by [SurveySession] and again on the laptop
 * to re-check self-filled responses, so both always agree.
 */
public class SurveyEvaluator(public val survey: Survey) {
    private val compiled = CompiledSurvey(survey)

    /** Evaluates [answers]; [knownRespondentIds] are respondent ids already used on this device. */
    public fun evaluate(answers: Map<String, Answer>, knownRespondentIds: Set<String> = emptySet()): Evaluation {
        val relevant = relevantQuestions(answers)
        val relevantIds = relevant.mapTo(linkedSetOf()) { it.id }
        val relevantAnswers = answers.filterKeys { it in relevantIds }.filterValues { !it.isBlank() }
        val context = EvaluationContext { name -> relevantAnswers[name].toValue() }
        val problems = relevant.mapNotNull { question -> validate(question, relevantAnswers[question.id], context) }
        val flags = ruleFlags(relevantAnswers, context) +
            BuiltInChecks.duplicateRespondent(survey, relevantAnswers, knownRespondentIds) +
            BuiltInChecks.straightLining(survey, relevant, relevantAnswers)
        return Evaluation(relevant, relevantAnswers, problems.associateBy { it.questionId }, flags)
    }

    private fun relevantQuestions(answers: Map<String, Answer>): List<Question> {
        val skipped = mutableSetOf<String>()
        val context = EvaluationContext { name -> if (name in skipped) Value.Missing else answers[name].toValue() }
        val relevant = mutableListOf<Question>()
        for (section in survey.sections) {
            val sectionShown = compiled.sectionRelevance[section.id]?.let { Evaluator.isTrue(it, context) } ?: true
            for (question in section.questions) {
                val shown = sectionShown &&
                    (compiled.questionRelevance[question.id]?.let { Evaluator.isTrue(it, context) } ?: true)
                if (shown) relevant += question else skipped += question.id
            }
        }
        return relevant
    }

    private fun validate(question: Question, answer: Answer?, context: EvaluationContext): Problem? {
        if (answer == null) {
            return if (question.required) Problem(question.id, REQUIRED_MESSAGE, isMissing = true) else null
        }
        val message = typeProblem(question, answer) ?: constraintProblem(question, answer, context)
        return message?.let { Problem(question.id, it, isMissing = false) }
    }

    private fun typeProblem(question: Question, answer: Answer): String? = when (question.type) {
        QuestionType.Integer, QuestionType.Decimal -> rangeProblem(question, numberOf(answer))
        QuestionType.SingleChoice, QuestionType.YesNo, QuestionType.Consent -> {
            val code = (answer as? Answer.Selected)?.code
            if (question.effectiveChoices.none { it.code == code }) "Choose one of the options" else null
        }
        QuestionType.MultipleChoice -> {
            val codes = (answer as? Answer.MultiSelected)?.codes.orEmpty()
            val known = question.choices.map { it.code }.toSet()
            if (codes.isEmpty() || !known.containsAll(codes)) "Choose from the options" else null
        }
        QuestionType.Date -> if (answer is Answer.Day) null else "Enter a date"
        QuestionType.ShortText, QuestionType.LongText -> if (answer is Answer.Text) null else "Enter text"
    }

    private fun numberOf(answer: Answer): Double? = when (answer) {
        is Answer.Whole -> answer.value.toDouble()
        is Answer.Decimal -> answer.value
        else -> null
    }

    private fun rangeProblem(question: Question, value: Double?): String? {
        if (value == null) return if (question.type == QuestionType.Integer) "Enter a whole number" else "Enter a number"
        val min = question.min
        val max = question.max
        val tooLow = min != null && value < min
        val tooHigh = max != null && value > max
        return when {
            !tooLow && !tooHigh -> null
            min != null && max != null ->
                "Enter a number from ${AnswerFormatter.formatNumber(min)} to ${AnswerFormatter.formatNumber(max)}"
            min != null -> "Enter a number of at least ${AnswerFormatter.formatNumber(min)}"
            else -> "Enter a number of at most ${AnswerFormatter.formatNumber(max ?: value)}"
        }
    }

    private fun constraintProblem(question: Question, answer: Answer, context: EvaluationContext): String? {
        val constraint = compiled.constraints[question.id] ?: return null
        val selfContext = object : EvaluationContext {
            override fun valueOf(name: String): Value = context.valueOf(name)
            override fun selfValue(): Value = answer.toValue()
        }
        if (Evaluator.isTrue(constraint, selfContext)) return null
        return question.constraintMessage?.takeIf { it.isNotBlank() } ?: "This answer is not allowed"
    }

    private fun ruleFlags(answers: Map<String, Answer>, context: EvaluationContext): List<Flag> =
        compiled.rules.mapNotNull { compiledRule ->
            val answeredInvolved = compiledRule.involvedQuestionIds.filter { it in answers }
            val hasData = answeredInvolved.isNotEmpty() || compiledRule.involvedQuestionIds.isEmpty()
            if (!hasData || !Evaluator.isTrue(compiledRule.condition, context)) return@mapNotNull null
            Flag(
                id = compiledRule.rule.id,
                severity = compiledRule.rule.severity,
                message = MessageTemplate.render(compiledRule.rule.message, survey, answers),
                questionIds = compiledRule.involvedQuestionIds,
                anchorQuestionId = answeredInvolved.lastOrNull(),
            )
        }

    /** A validation problem with one question's answer. */
    public data class Problem(
        val questionId: String,
        val message: String,
        val isMissing: Boolean,
    )

    /**
     * The result of [evaluate].
     *
     * @property relevantQuestions the questions that apply, in interview order.
     * @property relevantAnswers non-blank answers to relevant questions; skipped answers are excluded.
     * @property problems validation problems by question id.
     * @property flags quality flags that currently fire.
     */
    public data class Evaluation(
        val relevantQuestions: List<Question>,
        val relevantAnswers: Map<String, Answer>,
        val problems: Map<String, Problem>,
        val flags: List<Flag>,
    )

    private companion object {
        const val REQUIRED_MESSAGE = "This question needs an answer"
    }
}
