package dev.fieldnote.engine.expr

/**
 * A problem found while reading an expression.
 *
 * @property position zero-based character offset where the problem starts.
 */
public data class ExpressionError(
    val message: String,
    val position: Int,
) {
    override fun toString(): String = "$message (at position ${position + 1})"
}

/** Thrown internally by the tokenizer and parser; callers receive an [ExpressionError] instead. */
internal class ExpressionException(val error: ExpressionError) : Exception(error.toString())
