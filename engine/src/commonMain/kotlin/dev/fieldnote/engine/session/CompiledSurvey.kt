package dev.fieldnote.engine.session

import dev.fieldnote.engine.expr.Expr
import dev.fieldnote.engine.expr.Expression
import dev.fieldnote.engine.expr.references
import dev.fieldnote.engine.model.QualityRule
import dev.fieldnote.engine.model.Survey

/**
 * A survey with every expression parsed once, so the interview does not re-parse on each keystroke.
 *
 * Expressions that fail to parse are dropped: an unreadable skip condition shows the question,
 * an unreadable constraint accepts the answer and an unreadable rule never fires. The builder
 * prevents this from happening in practice.
 */
internal class CompiledSurvey(val survey: Survey) {
    val questionOrder: Map<String, Int> = survey.questions.withIndex().associate { it.value.id to it.index }
    val sectionRelevance: Map<String, Expr> = survey.sections.parsed { it.id to it.relevantIf }
    val questionRelevance: Map<String, Expr> = survey.questions.parsed { it.id to it.relevantIf }
    val constraints: Map<String, Expr> = survey.questions.parsed { it.id to it.constraint }
    val rules: List<CompiledRule> = survey.qualityRules.mapNotNull { rule ->
        Expression.parse(rule.condition).getOrNull()?.let { condition ->
            val involved = condition.references().filter { it in questionOrder }.sortedBy { questionOrder[it] }
            CompiledRule(rule, condition, involved)
        }
    }

    private fun <T> List<T>.parsed(select: (T) -> Pair<String, String?>): Map<String, Expr> =
        mapNotNull { item ->
            val (id, source) = select(item)
            source?.takeIf { it.isNotBlank() }?.let { Expression.parse(it).getOrNull() }?.let { id to it }
        }.toMap()
}

/** A quality rule with its parsed condition and the questions it reads, in survey order. */
internal data class CompiledRule(
    val rule: QualityRule,
    val condition: Expr,
    val involvedQuestionIds: List<String>,
)
