package dev.fieldnote.engine.expr

/**
 * Splits expression source text into [Token]s.
 *
 * Strings may use single or double quotes and support `\"`, `\'` and `\\` escapes.
 * A lone `.` stands for the answer of the question being validated.
 */
internal object Tokenizer {
    private val keywords = mapOf(
        "true" to TokenType.True,
        "false" to TokenType.False,
        "in" to TokenType.In,
    )

    private val twoCharOperators = mapOf(
        "==" to TokenType.Equal,
        "!=" to TokenType.NotEqual,
        "<=" to TokenType.LessOrEqual,
        ">=" to TokenType.GreaterOrEqual,
        "&&" to TokenType.And,
        "||" to TokenType.Or,
    )

    private val oneCharOperators = mapOf(
        '<' to TokenType.Less,
        '>' to TokenType.Greater,
        '!' to TokenType.Not,
        '+' to TokenType.Plus,
        '-' to TokenType.Minus,
        '*' to TokenType.Star,
        '/' to TokenType.Slash,
        '(' to TokenType.LeftParen,
        ')' to TokenType.RightParen,
        '[' to TokenType.LeftBracket,
        ']' to TokenType.RightBracket,
        ',' to TokenType.Comma,
    )

    fun tokenize(source: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var index = 0
        while (index < source.length) {
            val char = source[index]
            when {
                char.isWhitespace() -> index++
                char.isDigit() || (char == '.' && source.getOrNull(index + 1)?.isDigit() == true) -> {
                    index = readNumber(source, index, tokens)
                }
                char == '.' -> {
                    tokens += Token(TokenType.Self, ".", index)
                    index++
                }
                char == '"' || char == '\'' -> index = readString(source, index, tokens)
                char.isLetter() || char == '_' -> index = readWord(source, index, tokens)
                else -> index = readOperator(source, index, tokens)
            }
        }
        tokens += Token(TokenType.End, "", source.length)
        return tokens
    }

    private fun readNumber(source: String, start: Int, tokens: MutableList<Token>): Int {
        var index = start
        var seenDot = false
        while (index < source.length && (source[index].isDigit() || (source[index] == '.' && !seenDot))) {
            if (source[index] == '.') seenDot = true
            index++
        }
        if (index < source.length && (source[index].isLetter() || source[index] == '_')) {
            fail("Unexpected '${source[index]}' after number", index)
        }
        tokens += Token(TokenType.Number, source.substring(start, index), start)
        return index
    }

    private fun readString(source: String, start: Int, tokens: MutableList<Token>): Int {
        val quote = source[start]
        val value = StringBuilder()
        var index = start + 1
        while (index < source.length && source[index] != quote) {
            if (source[index] == '\\' && index + 1 < source.length) {
                index++
            }
            value.append(source[index])
            index++
        }
        if (index >= source.length) fail("Unterminated text: missing closing $quote", start)
        tokens += Token(TokenType.StringLiteral, value.toString(), start)
        return index + 1
    }

    private fun readWord(source: String, start: Int, tokens: MutableList<Token>): Int {
        var index = start
        while (index < source.length && (source[index].isLetterOrDigit() || source[index] == '_')) index++
        val word = source.substring(start, index)
        tokens += Token(keywords[word] ?: TokenType.Identifier, word, start)
        return index
    }

    private fun readOperator(source: String, start: Int, tokens: MutableList<Token>): Int {
        val pair = source.substring(start, minOf(start + 2, source.length))
        twoCharOperators[pair]?.let {
            tokens += Token(it, pair, start)
            return start + 2
        }
        val char = source[start]
        val single = oneCharOperators[char]
        when {
            single != null -> tokens += Token(single, char.toString(), start)
            char == '=' -> fail("Use '==' to compare values", start)
            char == '&' -> fail("Use '&&' for 'and'", start)
            char == '|' -> fail("Use '||' for 'or'", start)
            else -> fail("Unexpected character '$char'", start)
        }
        return start + 1
    }

    private fun fail(message: String, position: Int): Nothing =
        throw ExpressionException(ExpressionError(message, position))
}
