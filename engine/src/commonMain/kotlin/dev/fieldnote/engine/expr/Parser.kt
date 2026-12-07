package dev.fieldnote.engine.expr

/**
 * A recursive-descent parser turning tokens into an [Expr] tree.
 *
 * Precedence, loosest first: `||`, `&&`, `== !=`, `< <= > >= in`, `+ -`, `* /`, unary `! -`.
 */
internal class Parser private constructor(private val tokens: List<Token>) {
    private var current = 0

    private fun parseAll(): Expr {
        if (peek().type == TokenType.End) fail("Expression is empty", 0)
        val expression = or()
        val trailing = peek()
        if (trailing.type != TokenType.End) fail("Unexpected '${trailing.text}'", trailing.position)
        return expression
    }

    private fun or(): Expr = leftAssociative(::and, mapOf(TokenType.Or to BinaryOperator.Or))

    private fun and(): Expr = leftAssociative(::equality, mapOf(TokenType.And to BinaryOperator.And))

    private fun equality(): Expr = leftAssociative(
        ::comparison,
        mapOf(TokenType.Equal to BinaryOperator.Equal, TokenType.NotEqual to BinaryOperator.NotEqual),
    )

    private fun comparison(): Expr = leftAssociative(
        ::additive,
        mapOf(
            TokenType.Less to BinaryOperator.Less,
            TokenType.LessOrEqual to BinaryOperator.LessOrEqual,
            TokenType.Greater to BinaryOperator.Greater,
            TokenType.GreaterOrEqual to BinaryOperator.GreaterOrEqual,
            TokenType.In to BinaryOperator.In,
        ),
    )

    private fun additive(): Expr = leftAssociative(
        ::multiplicative,
        mapOf(TokenType.Plus to BinaryOperator.Plus, TokenType.Minus to BinaryOperator.Minus),
    )

    private fun multiplicative(): Expr = leftAssociative(
        ::unary,
        mapOf(TokenType.Star to BinaryOperator.Times, TokenType.Slash to BinaryOperator.Divide),
    )

    private fun leftAssociative(operand: () -> Expr, operators: Map<TokenType, BinaryOperator>): Expr {
        var left = operand()
        while (true) {
            val operator = operators[peek().type] ?: return left
            val token = advance()
            left = Expr.Binary(operator, left, operand(), token.position)
        }
    }

    private fun unary(): Expr {
        val token = peek()
        return when (token.type) {
            TokenType.Not -> {
                advance()
                Expr.Unary(UnaryOperator.Not, unary(), token.position)
            }
            TokenType.Minus -> {
                advance()
                Expr.Unary(UnaryOperator.Negate, unary(), token.position)
            }
            else -> primary()
        }
    }

    private fun primary(): Expr {
        val token = advance()
        return when (token.type) {
            TokenType.Number -> Expr.NumberLiteral(parseNumber(token), token.position)
            TokenType.StringLiteral -> Expr.TextLiteral(token.text, token.position)
            TokenType.True -> Expr.BooleanLiteral(true, token.position)
            TokenType.False -> Expr.BooleanLiteral(false, token.position)
            TokenType.Self -> Expr.SelfReference(token.position)
            TokenType.Identifier -> if (peek().type == TokenType.LeftParen) {
                call(token)
            } else {
                Expr.Reference(token.text, token.position)
            }
            TokenType.LeftParen -> {
                val inner = or()
                expect(TokenType.RightParen, "Missing ')' to close the '(' at position ${token.position + 1}")
                inner
            }
            TokenType.LeftBracket -> list(token)
            TokenType.End -> fail("Expression ends too early", token.position)
            else -> fail("Unexpected '${token.text}'", token.position)
        }
    }

    private fun call(name: Token): Expr {
        advance()
        val arguments = mutableListOf<Expr>()
        if (peek().type != TokenType.RightParen) {
            do {
                arguments += or()
            } while (match(TokenType.Comma))
        }
        expect(TokenType.RightParen, "Missing ')' after the arguments of ${name.text}")
        return Expr.Call(name.text, arguments, name.position)
    }

    private fun list(open: Token): Expr {
        val items = mutableListOf<Expr>()
        if (peek().type != TokenType.RightBracket) {
            do {
                items += or()
            } while (match(TokenType.Comma))
        }
        expect(TokenType.RightBracket, "Missing ']' to close the list")
        return Expr.ListLiteral(items, open.position)
    }

    private fun parseNumber(token: Token): Double =
        token.text.toDoubleOrNull() ?: fail("'${token.text}' is not a number", token.position)

    private fun peek(): Token = tokens[current]

    private fun advance(): Token {
        val token = tokens[current]
        if (token.type != TokenType.End) current++
        return token
    }

    private fun match(type: TokenType): Boolean {
        if (peek().type != type) return false
        advance()
        return true
    }

    private fun expect(type: TokenType, message: String) {
        if (!match(type)) fail(message, peek().position)
    }

    private fun fail(message: String, position: Int): Nothing =
        throw ExpressionException(ExpressionError(message, position))

    companion object {
        fun parse(tokens: List<Token>): Expr = Parser(tokens).parseAll()
    }
}
