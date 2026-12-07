package dev.fieldnote.engine.expr

/**
 * Entry point of the expression language used for skip logic, validation and quality rules.
 *
 * The language is deliberately small and safe: it can read answers and compute, but it
 * cannot call arbitrary code. There is no reflection and no `eval`.
 */
public object Expression {
    /** Parses [source] into an expression tree, or reports the first problem and its position. */
    public fun parse(source: String): ParseResult = try {
        ParseResult.Success(Parser.parse(Tokenizer.tokenize(source)))
    } catch (exception: ExpressionException) {
        ParseResult.Failure(exception.error)
    }
}

/** The outcome of [Expression.parse]. */
public sealed interface ParseResult {
    /** The expression was read successfully. */
    public data class Success(val expression: Expr) : ParseResult

    /** The expression could not be read; [error] says why and where. */
    public data class Failure(val error: ExpressionError) : ParseResult

    /** Returns the parsed expression, or `null` on failure. */
    public fun getOrNull(): Expr? = (this as? Success)?.expression
}
