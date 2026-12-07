package dev.fieldnote.engine.expr

/** Supplies answer values to the [Evaluator]. */
public fun interface EvaluationContext {
    /** Returns the value of the question named [name], or [Value.Missing] when unanswered or skipped. */
    public fun valueOf(name: String): Value

    /** Returns the value that `.` stands for; only meaningful inside a constraint. */
    public fun selfValue(): Value = Value.Missing
}

/**
 * Evaluates parsed expressions. Evaluation never throws: type mismatches and missing
 * answers yield [Value.Missing] or `false`, because a crash in the field is worse than a
 * rule that stays quiet. Design-time mistakes are caught by [ExpressionChecker] instead.
 */
public object Evaluator {
    /** Evaluates [expression] against [context]. */
    public fun evaluate(expression: Expr, context: EvaluationContext): Value = when (expression) {
        is Expr.NumberLiteral -> Value.Number(expression.value)
        is Expr.TextLiteral -> Value.Text(expression.value)
        is Expr.BooleanLiteral -> Value.Bool(expression.value)
        is Expr.Reference -> context.valueOf(expression.name)
        is Expr.SelfReference -> context.selfValue()
        is Expr.ListLiteral -> Value.ListOf(expression.items.map { evaluate(it, context) })
        is Expr.Unary -> unary(expression, context)
        is Expr.Binary -> binary(expression, context)
        is Expr.Call -> call(expression, context)
    }

    /** Evaluates [expression] as a condition: true only when the result is boolean `true`. */
    public fun isTrue(expression: Expr, context: EvaluationContext): Boolean = evaluate(expression, context).isTrue()

    private fun unary(expression: Expr.Unary, context: EvaluationContext): Value {
        val operand = evaluate(expression.operand, context)
        return when (expression.operator) {
            UnaryOperator.Not -> Value.Bool(!operand.isTrue())
            UnaryOperator.Negate -> if (operand is Value.Number) Value.Number(-operand.value) else Value.Missing
        }
    }

    private fun binary(expression: Expr.Binary, context: EvaluationContext): Value {
        val operator = expression.operator
        if (operator == BinaryOperator.And) {
            return Value.Bool(isTrue(expression.left, context) && isTrue(expression.right, context))
        }
        if (operator == BinaryOperator.Or) {
            return Value.Bool(isTrue(expression.left, context) || isTrue(expression.right, context))
        }
        val left = evaluate(expression.left, context)
        val right = evaluate(expression.right, context)
        return when (operator) {
            BinaryOperator.Equal -> Value.Bool(areEqual(left, right))
            BinaryOperator.NotEqual -> Value.Bool(!areEqual(left, right))
            BinaryOperator.Less -> Value.Bool(compare(left, right)?.let { it < 0 } ?: false)
            BinaryOperator.LessOrEqual -> Value.Bool(compare(left, right)?.let { it <= 0 } ?: false)
            BinaryOperator.Greater -> Value.Bool(compare(left, right)?.let { it > 0 } ?: false)
            BinaryOperator.GreaterOrEqual -> Value.Bool(compare(left, right)?.let { it >= 0 } ?: false)
            BinaryOperator.In -> Value.Bool(isIn(left, right))
            BinaryOperator.Plus -> arithmetic(left, right) { a, b -> a + b }
            BinaryOperator.Minus -> arithmetic(left, right) { a, b -> a - b }
            BinaryOperator.Times -> arithmetic(left, right) { a, b -> a * b }
            BinaryOperator.Divide -> if (right is Value.Number && right.value == 0.0) {
                Value.Missing
            } else {
                arithmetic(left, right) { a, b -> a / b }
            }
            BinaryOperator.And, BinaryOperator.Or -> error("handled above")
        }
    }

    private fun call(expression: Expr.Call, context: EvaluationContext): Value {
        val function = Functions.byName(expression.name)
        if (function == null || expression.arguments.size != function.arity) return Value.Missing
        val subject = evaluate(expression.arguments[0], context)
        return when (function) {
            Functions.CountSelected -> Value.Number(selectedCodes(subject).size.toDouble())
            Functions.IsAnswered -> Value.Bool(subject != Value.Missing)
            Functions.Selected -> {
                val code = evaluate(expression.arguments[1], context)
                Value.Bool(selectedCodes(subject).any { areEqual(it, code) })
            }
        }
    }

    private fun selectedCodes(value: Value): List<Value> = when (value) {
        is Value.ListOf -> value.items
        Value.Missing -> emptyList()
        else -> listOf(value)
    }

    private fun areEqual(left: Value, right: Value): Boolean = when {
        left is Value.ListOf && right is Value.ListOf -> left.items.toSet() == right.items.toSet()
        else -> left == right
    }

    private fun compare(left: Value, right: Value): Int? = when {
        left is Value.Number && right is Value.Number -> left.value.compareTo(right.value)
        left is Value.Text && right is Value.Text -> left.value.compareTo(right.value)
        else -> null
    }

    private fun isIn(left: Value, right: Value): Boolean {
        if (right !is Value.ListOf || left == Value.Missing) return false
        return if (left is Value.ListOf) {
            left.items.any { item -> right.items.any { areEqual(item, it) } }
        } else {
            right.items.any { areEqual(left, it) }
        }
    }

    private inline fun arithmetic(left: Value, right: Value, operation: (Double, Double) -> Double): Value =
        if (left is Value.Number && right is Value.Number) {
            Value.Number(operation(left.value, right.value))
        } else {
            Value.Missing
        }
}
