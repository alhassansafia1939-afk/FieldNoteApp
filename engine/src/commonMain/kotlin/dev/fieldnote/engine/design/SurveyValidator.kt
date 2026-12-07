package dev.fieldnote.engine.design

import dev.fieldnote.engine.expr.ExpressionChecker
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.session.Flag

/**
 * Checks a survey design before it is published or accepted from the AI drafter.
 *
 * Errors make the survey unusable in the field; warnings are shown in the builder but do not
 * block publishing.
 */
public object SurveyValidator {
    private val idPattern = Regex("^[a-z][a-z0-9_]{0,63}$")

    /** A design problem. [location] names the question, section or rule it concerns. */
    public data class Issue(
        val location: String,
        val message: String,
        val isError: Boolean,
    )

    /** Returns every problem found in [survey]. */
    public fun validate(survey: Survey): List<Issue> = buildList {
        if (survey.title.isBlank()) add(Issue("survey", "The survey needs a title", isError = true))
        if (survey.questions.isEmpty()) add(Issue("survey", "Add at least one question", isError = true))
        checkIds(survey)
        survey.questions.forEach { question ->
            val where = "question ${question.id}"
            if (question.label.isBlank()) add(Issue(where, "The question text is empty", isError = true))
            if (question.type == QuestionType.SingleChoice || question.type == QuestionType.MultipleChoice) {
                checkChoices(where, question.choices.map { it.code to it.label })
            }
            val min = question.min
            val max = question.max
            if (min != null && max != null && min > max) {
                add(Issue(where, "The minimum is larger than the maximum", isError = true))
            }
            question.relevantIf?.let { addExpressionIssues("$where, show if", it, survey, allowSelf = false) }
            question.constraint?.let { addExpressionIssues("$where, constraint", it, survey, allowSelf = true) }
        }
        survey.sections.forEach { section ->
            section.relevantIf?.let { addExpressionIssues("section ${section.id}, show if", it, survey, false) }
        }
        survey.qualityRules.forEach { rule ->
            val where = "rule ${rule.id}"
            if (rule.message.isBlank()) add(Issue(where, "The flag message is empty", isError = true))
            addExpressionIssues(where, rule.condition, survey, allowSelf = false)
        }
        checkConsentPosition(survey)
        survey.settings.respondentIdQuestion?.let { id ->
            if (survey.question(id) == null) {
                add(Issue("settings", "The respondent ID question '$id' does not exist", isError = true))
            }
        }
    }

    /** True when [survey] has no errors. */
    public fun isPublishable(survey: Survey): Boolean = validate(survey).none { it.isError }

    private fun MutableList<Issue>.checkIds(survey: Survey) {
        val questionIds = survey.questions.map { it.id }
        questionIds.filter { !idPattern.matches(it) }.forEach {
            add(Issue("question $it", "Ids must start with a letter and use only a-z, 0-9 and _", isError = true))
        }
        duplicates(questionIds).forEach { add(Issue("question $it", "The id '$it' is used twice", isError = true)) }
        duplicates(survey.sections.map { it.id }).forEach {
            add(Issue("section $it", "The section id '$it' is used twice", isError = true))
        }
        val ruleIds = survey.qualityRules.map { it.id }
        duplicates(ruleIds).forEach { add(Issue("rule $it", "The rule id '$it' is used twice", isError = true)) }
        ruleIds.filter { it.startsWith(Flag.BUILT_IN_PREFIX) }.forEach {
            add(Issue("rule $it", "Rule ids cannot start with '_'", isError = true))
        }
    }

    private fun MutableList<Issue>.checkChoices(where: String, choices: List<Pair<String, String>>) {
        if (choices.size < 2) add(Issue(where, "Add at least two choices", isError = true))
        duplicates(choices.map { it.first }).forEach {
            add(Issue(where, "The choice code '$it' is used twice", isError = true))
        }
        choices.filter { it.first.isBlank() || it.second.isBlank() }.forEach { _ ->
            add(Issue(where, "Every choice needs a code and a label", isError = true))
        }
    }

    private fun MutableList<Issue>.addExpressionIssues(where: String, source: String, survey: Survey, allowSelf: Boolean) {
        if (source.isBlank()) return
        ExpressionChecker.check(source, survey, allowSelf).forEach {
            add(Issue(where, "${it.message} (at position ${it.position + 1})", it.isError))
        }
    }

    private fun MutableList<Issue>.checkConsentPosition(survey: Survey) {
        val consentIndex = survey.questions.indexOfFirst { it.type == QuestionType.Consent }
        if (consentIndex > 0) add(Issue("survey", "The consent question must be the first question", isError = true))
        if (survey.questions.count { it.type == QuestionType.Consent } > 1) {
            add(Issue("survey", "Use only one consent question", isError = true))
        }
    }

    private fun duplicates(values: List<String>): Set<String> =
        values.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
}
