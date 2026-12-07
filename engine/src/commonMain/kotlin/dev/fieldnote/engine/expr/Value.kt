package dev.fieldnote.engine.expr

/**
 * A runtime value produced while evaluating an expression.
 *
 * [Missing] stands for an unanswered or skipped question. It never equals an answer and
 * makes ordering comparisons false, so rules do not fire on incomplete data.
 */
public sealed interface Value {
    /** A number. Whole and decimal answers both become numbers. */
    public data class Number(val value: Double) : Value

    /** Text, including choice codes and ISO dates (`2026-12-07`), which compare correctly as text. */
    public data class Text(val value: String) : Value

    /** A boolean. */
    public data class Bool(val value: Boolean) : Value

    /** A list, such as the codes of a multiple-choice answer. */
    public data class ListOf(val items: List<Value>) : Value

    /** No answer. */
    public data object Missing : Value

    /** Returns this value as a condition: only `true` is true; everything else, including [Missing], is false. */
    public fun isTrue(): Boolean = this is Bool && value
}
