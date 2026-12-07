package dev.fieldnote.engine.session

import dev.fieldnote.engine.model.Severity

/**
 * A quality flag raised by a rule or a built-in check.
 *
 * @property id the rule id, or a built-in id starting with `_`.
 * @property questionIds the questions involved, in survey order.
 * @property anchorQuestionId the question on whose screen the flag is shown, or `null`
 * when it is only shown on the review screen.
 */
public data class Flag(
    val id: String,
    val severity: Severity,
    val message: String,
    val questionIds: List<String>,
    val anchorQuestionId: String?,
) {
    /** True for flags produced by Fieldnote itself rather than by a researcher's rule. */
    val isBuiltIn: Boolean get() = id.startsWith(BUILT_IN_PREFIX)

    public companion object {
        /** Prefix of built-in flag ids, which researchers cannot use for their own rules. */
        public const val BUILT_IN_PREFIX: String = "_"

        /** The interview was completed faster than the survey's minimum duration. */
        public const val TOO_FAST: String = "_too_fast"

        /** The respondent id was already used on this device. */
        public const val DUPLICATE_ID: String = "_duplicate_id"

        /** Prefix of straight-lining flags; the grid name follows. */
        public const val STRAIGHT_LINE_PREFIX: String = "_straight_line_"
    }
}
