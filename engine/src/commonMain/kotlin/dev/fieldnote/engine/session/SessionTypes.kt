package dev.fieldnote.engine.session

import dev.fieldnote.engine.model.Answer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** Who is filling in the survey. */
@Serializable
public enum class SessionMode {
    /** A trained enumerator interviewing a respondent; quality flags are shown and must be resolved. */
    @SerialName("enumerator")
    Enumerator,

    /** A respondent filling in the survey alone in a browser; quality flags are recorded, not shown. */
    @SerialName("self")
    SelfFill,
}

/** How a finished interview ended. */
@Serializable
public enum class Outcome {
    /** All questions were answered. */
    @SerialName("completed")
    Completed,

    /** The respondent declined consent; only the refusal is recorded. */
    @SerialName("refused")
    Refused,
}

/** Where an interview currently is. */
public sealed interface Position {
    /** Showing one question. */
    public data class Asking(val questionId: String) : Position

    /** All questions are behind; the summary screen lists anything left to fix before finishing. */
    public data object Review : Position

    /** The interview has ended with [outcome]. */
    public data class Finished(val outcome: Outcome) : Position
}

/** Something that blocks finishing the interview, listed on the review screen. */
public sealed interface ReviewIssue {
    /** The question the issue is about, to jump to when tapped. */
    public val questionId: String?

    /** A relevant question is unanswered or invalid. */
    public data class Unanswered(override val questionId: String, val message: String) : ReviewIssue

    /** A quality flag has not been corrected or confirmed. */
    public data class UnresolvedFlag(val flag: Flag) : ReviewIssue {
        override val questionId: String? get() = flag.anchorQuestionId
    }
}

/**
 * Everything needed to resume an interview later, for example after the app was closed.
 * Saved as JSON in the draft store.
 */
@Serializable
public data class SessionSnapshot(
    val surveyId: String,
    val surveyVersion: Int,
    val mode: SessionMode,
    val answers: Map<String, Answer>,
    val currentQuestionId: String? = null,
    val atReview: Boolean = false,
    val outcome: Outcome? = null,
    val history: List<String> = emptyList(),
    val confirmations: Map<String, String> = emptyMap(),
    val startedAt: Instant,
    val finishedAt: Instant? = null,
    val questionMillis: Map<String, Long> = emptyMap(),
    val knownRespondentIds: Set<String> = emptySet(),
)
