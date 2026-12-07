package dev.fieldnote.engine.expr

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ParserTest {
    private fun parse(source: String): Expr = assertIs<ParseResult.Success>(Expression.parse(source)).expression

    private fun error(source: String): ExpressionError = assertIs<ParseResult.Failure>(Expression.parse(source)).error

    @Test
    fun andBindsTighterThanOr() {
        val expression = assertIs<Expr.Binary>(parse("a || b && c"))
        assertEquals(BinaryOperator.Or, expression.operator)
        assertEquals(BinaryOperator.And, assertIs<Expr.Binary>(expression.right).operator)
    }

    @Test
    fun comparisonBindsTighterThanAnd() {
        val expression = assertIs<Expr.Binary>(parse("age < 18 && x == \"y\""))
        assertEquals(BinaryOperator.And, expression.operator)
        assertEquals(BinaryOperator.Less, assertIs<Expr.Binary>(expression.left).operator)
        assertEquals(BinaryOperator.Equal, assertIs<Expr.Binary>(expression.right).operator)
    }

    @Test
    fun arithmeticFollowsUsualPrecedence() {
        val expression = assertIs<Expr.Binary>(parse("1 + 2 * 3"))
        assertEquals(BinaryOperator.Plus, expression.operator)
        assertEquals(BinaryOperator.Times, assertIs<Expr.Binary>(expression.right).operator)
    }

    @Test
    fun parenthesesOverridePrecedence() {
        val expression = assertIs<Expr.Binary>(parse("(a || b) && c"))
        assertEquals(BinaryOperator.And, expression.operator)
    }

    @Test
    fun parsesUnaryOperators() {
        val not = assertIs<Expr.Unary>(parse("!is_answered(q)"))
        assertEquals(UnaryOperator.Not, not.operator)
        assertIs<Expr.Call>(not.operand)
        assertEquals(UnaryOperator.Negate, assertIs<Expr.Unary>(parse("-5")).operator)
    }

    @Test
    fun parsesListsAndIn() {
        val expression = assertIs<Expr.Binary>(parse("q in [\"a\", \"b\"]"))
        assertEquals(BinaryOperator.In, expression.operator)
        assertEquals(2, assertIs<Expr.ListLiteral>(expression.right).items.size)
        assertEquals(0, assertIs<Expr.ListLiteral>(parse("[]")).items.size)
    }

    @Test
    fun parsesCallsWithArguments() {
        val call = assertIs<Expr.Call>(parse("selected(q, \"x\")"))
        assertEquals("selected", call.name)
        assertEquals(2, call.arguments.size)
    }

    @Test
    fun collectsReferences() {
        assertEquals(
            setOf("age", "marital", "q"),
            parse("age < 30 && marital == \"m\" || count_selected(q) > 1").references()
        )
    }

    @Test
    fun reportsEmptyExpression() {
        assertEquals(ExpressionError("Expression is empty", 0), error("   "))
    }

    @Test
    fun reportsMissingClosingParenthesisAtEnd() {
        val problem = error("(age > 3")
        assertEquals(8, problem.position)
    }

    @Test
    fun reportsTrailingTokens() {
        val problem = error("age > 3 4")
        assertEquals("Unexpected '4'", problem.message)
        assertEquals(8, problem.position)
    }

    @Test
    fun reportsDanglingOperator() {
        val problem = error("age >")
        assertEquals("Expression ends too early", problem.message)
        assertEquals(5, problem.position)
    }

    @Test
    fun reportsUnexpectedOperatorAtStart() {
        assertEquals(0, error("&& a").position)
    }

    @Test
    fun reportsUnclosedList() {
        assertEquals("Missing ']' to close the list", error("q in [\"a\"").message)
    }

    @Test
    fun errorToStringUsesOneBasedPosition() {
        assertEquals("Unexpected '4' (at position 9)", error("age > 3 4").toString())
    }
}
