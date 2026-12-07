package dev.fieldnote.engine.expr

import dev.fieldnote.engine.model.Question
import dev.fieldnote.engine.model.Survey

/**
 * Design-time checks for expressions, used by the survey builder for live feedback and by
 * the AI drafter to reject invalid output.
 *
 * Errors make an expression unusable; warnings point at likely mistakes such as comparing
 * a choice question with a code it does not have.
 */
public object ExpressionChecker {
    /** A problem found in an expression. */
    public data class Issue(
        val message: String,
        val position: Int,
        val isError: Boolean,
    )

    /**
     * Parses and checks [source] against [survey].
     *
     * @param allowSelf whether `.` is allowed, which is true for constraints only.
     */
    public fun check(source: String, survey: Survey, allowSelf: Boolean = false): List<Issue> =
        when (val result = Expression.parse(source)) {
            is ParseResult.Failure -> listOf(Issue(result.error.message, result.error.position, isError = true))
            is ParseResult.Success -> check(result.expression, survey, allowSelf)
        }

    /** Checks an already parsed [expression] against [survey]. */
    public fun check(expression: Expr, survey: Survey, allowSelf: Boolean = false): List<Issue> {
        val issues = mutableListOf<Issue>()
        val ids = survey.questions.associateBy { it.id }
        fun visit(node: Expr) {
            when (node) {
                is Expr.Reference -> if (node.name !in ids) {
                    issues += Issue("There is no question with the id '${node.name}'", node.position, isError = true)
                }
                is Expr.SelfReference -> if (!allowSelf) {
                    issues += Issue("'.' can only be used in a constraint", node.position, isError = true)
                }
                is Expr.Call -> {
                    checkCall(node, ids, issues)
                    node.arguments.forEach(::visit)
                }
                is Expr.Binary -> {
                    checkChoiceComparison(node, ids, issues)
                    visit(node.left)
                    visit(node.right)
                }
                is Expr.Unary -> visit(node.operand)
                is Expr.ListLiteral -> node.items.forEach(::visit)
                is Expr.NumberLiteral, is Expr.TextLiteral, is Expr.BooleanLiteral -> Unit
            }
        }
        visit(expression)
        return issues
    }

    private fun checkCall(node: Expr.Call, ids: Map<String, Question>, issues: MutableList<Issue>) {
        val function = Functions.byName(node.name)
        if (function == null) {
            val known = Functions.entries.joinToString { it.functionName }
            issues += Issue("Unknown function '${node.name}'. Available: $known", node.position, isError = true)
            return
        }
        if (node.arguments.size != function.arity) {
            val noun = if (function.arity == 1) "argument" else "arguments"
            issues += Issue("${node.name} takes ${function.arity} $noun", node.position, isError = true)
            return
        }
        val subject = node.arguments[0]
        if (subject !is Expr.Reference && subject !is Expr.SelfReference) {
            issues += Issue("${node.name} needs a question id as its first argument", subject.position, isError = true)
        }
        if (function == Functions.Selected && subject is Expr.Reference) {
            val code = node.arguments[1]
            val question = ids[subject.name]
            if (question != null && code is Expr.TextLiteral) checkCode(question, code, issues)
        }
    }

    private fun checkChoiceComparison(node: Expr.Binary, ids: Map<String, Question>, issues: MutableList<Issue>) {
        val comparesValues = node.operator == BinaryOperator.Equal ||
            node.operator == BinaryOperator.NotEqual ||
            node.operator == BinaryOperator.In
        if (!comparesValues) return
        val reference = node.left as? Expr.Reference ?: node.right as? Expr.Reference ?: return
        val question = ids[reference.name] ?: return
        if (!question.type.isChoice) return
        val other = if (node.left === reference) node.right else node.left
        val literals = when (other) {
            is Expr.TextLiteral -> listOf(other)
            is Expr.ListLiteral -> other.items.filterIsInstance<Expr.TextLiteral>()
            else -> emptyList()
        }
        literals.forEach { checkCode(question, it, issues) }
    }

    private fun checkCode(question: Question, literal: Expr.TextLiteral, issues: MutableList<Issue>) {
        val codes = question.effectiveChoices.map { it.code }
        if (literal.value !in codes) {
            issues += Issue(
                "'${literal.value}' is not a choice of ${question.id} (choices: ${codes.joinToString()})",
                literal.position,
                isError = false,
            )
        }
    }
}
