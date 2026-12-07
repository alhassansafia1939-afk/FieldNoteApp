package dev.fieldnote.engine.expr

/** The built-in functions available in expressions. */
public enum class Functions(
    public val functionName: String,
    public val arity: Int,
    public val description: String,
) {
    /** `count_selected(q)`: how many choices of a multiple-choice question are selected. */
    CountSelected("count_selected", 1, "Number of selected choices of a multiple-choice question"),

    /** `is_answered(q)`: whether the question has an answer. */
    IsAnswered("is_answered", 1, "True when the question has an answer"),

    /** `selected(q, "code")`: whether a choice is selected in a choice question. */
    Selected("selected", 2, "True when the given choice code is selected"),
    ;

    public companion object {
        /** Finds a function by its name as written in an expression. */
        public fun byName(name: String): Functions? = entries.firstOrNull { it.functionName == name }
    }
}
