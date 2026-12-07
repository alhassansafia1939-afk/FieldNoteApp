package dev.fieldnote.engine.expr

/** A lexical token with its zero-based [position] in the source text. */
public data class Token(
    val type: TokenType,
    val text: String,
    val position: Int,
)

/** The kinds of tokens the expression language recognises. */
public enum class TokenType {
    Number,
    StringLiteral,
    Identifier,
    Self,
    True,
    False,
    In,
    And,
    Or,
    Not,
    Equal,
    NotEqual,
    Less,
    LessOrEqual,
    Greater,
    GreaterOrEqual,
    Plus,
    Minus,
    Star,
    Slash,
    LeftParen,
    RightParen,
    LeftBracket,
    RightBracket,
    Comma,
    End,
}
