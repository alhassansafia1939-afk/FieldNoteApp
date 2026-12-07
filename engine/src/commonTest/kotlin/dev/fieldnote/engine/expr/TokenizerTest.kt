package dev.fieldnote.engine.expr

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TokenizerTest {
    private fun types(source: String) = Tokenizer.tokenize(source).map { it.type }

    @Test
    fun readsOperatorsAndKeywords() {
        assertEquals(
            listOf(
                TokenType.Identifier, TokenType.GreaterOrEqual, TokenType.Number, TokenType.And,
                TokenType.Not, TokenType.True, TokenType.Or, TokenType.Identifier, TokenType.In,
                TokenType.LeftBracket, TokenType.StringLiteral, TokenType.Comma, TokenType.StringLiteral,
                TokenType.RightBracket, TokenType.End,
            ),
            types("age >= 18 && !true || q in [\"a\", 'b']"),
        )
    }

    @Test
    fun readsDecimalNumbersAndSelf() {
        val tokens = Tokenizer.tokenize(". < 2.5 + .5")
        assertEquals(TokenType.Self, tokens[0].type)
        assertEquals("2.5", tokens[2].text)
        assertEquals(".5", tokens[4].text)
    }

    @Test
    fun recordsPositions() {
        val tokens = Tokenizer.tokenize("  age == 3")
        assertEquals(listOf(2, 6, 9, 10), tokens.map { it.position })
    }

    @Test
    fun readsEscapesInStrings() {
        val token = Tokenizer.tokenize("""q == "say \"hi\"" """)[2]
        assertEquals("say \"hi\"", token.text)
    }

    @Test
    fun rejectsSingleEquals() {
        val error = assertFailsWith<ExpressionException> { Tokenizer.tokenize("age = 3") }.error
        assertEquals(4, error.position)
        assertEquals("Use '==' to compare values", error.message)
    }

    @Test
    fun rejectsUnterminatedString() {
        val error = assertFailsWith<ExpressionException> { Tokenizer.tokenize("q == \"abc") }.error
        assertEquals(5, error.position)
    }

    @Test
    fun rejectsSingleAmpersandAndPipe() {
        assertEquals(
            "Use '&&' for 'and'",
            assertFailsWith<ExpressionException> { Tokenizer.tokenize("a & b") }.error.message
        )
        assertEquals(
            "Use '||' for 'or'",
            assertFailsWith<ExpressionException> { Tokenizer.tokenize("a | b") }.error.message
        )
    }

    @Test
    fun rejectsUnknownCharacters() {
        val error = assertFailsWith<ExpressionException> { Tokenizer.tokenize("a # b") }.error
        assertEquals(2, error.position)
    }

    @Test
    fun rejectsLettersGluedToNumbers() {
        assertFailsWith<ExpressionException> { Tokenizer.tokenize("12abc") }
    }
}
