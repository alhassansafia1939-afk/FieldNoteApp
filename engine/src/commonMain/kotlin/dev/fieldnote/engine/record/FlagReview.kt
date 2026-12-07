package dev.fieldnote.engine.record

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** The researcher's decision about a flag, made on the dashboard. */
@Serializable
public data class FlagReview(
    val responseId: String,
    val ruleId: String,
    val decision: ReviewDecision,
    val note: String = "",
    val reviewedAt: Instant,
)

/** Possible decisions about a flagged response. */
@Serializable
public enum class ReviewDecision(public val code: String) {
    /** The data is plausible and kept as is. */
    @SerialName("accepted")
    Accepted("accepted"),

    /** Someone should go back to the respondent or enumerator. */
    @SerialName("follow_up")
    FollowUp("follow_up"),
    ;

    public companion object {
        /** Finds a decision by its [code], as stored in the database. */
        public fun fromCode(code: String): ReviewDecision? = entries.firstOrNull { it.code == code }
    }
}
