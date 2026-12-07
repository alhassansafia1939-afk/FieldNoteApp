package dev.fieldnote.engine.record

import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.Severity
import dev.fieldnote.engine.session.Flag
import dev.fieldnote.engine.session.Outcome
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/**
 * One immutable version of a completed (or refused) interview.
 *
 * Records are append-only: editing a completed interview creates a new record with the same
 * [responseId] and a higher [revision]. Sync and storage never overwrite an existing [id], which
 * makes uploads idempotent.
 *
 * @property id unique id of this version.
 * @property responseId id shared by all versions of the same interview.
 * @property revision 1 for the original, increasing with each edit.
 * @property deviceId the phone or browser that produced the record.
 * @property collector the enumerator's name, or "Self-fill" for respondents.
 * @property durationSeconds active interview time, excluding pauses.
 * @property questionSeconds active time per question, for spotting rushed sections.
 */
@Serializable
public data class ResponseRecord(
    val id: String,
    val responseId: String,
    val revision: Int = 1,
    val surveyId: String,
    val surveyVersion: Int,
    val deviceId: String,
    val collector: String,
    val source: Source,
    val outcome: Outcome,
    val startedAt: Instant,
    val completedAt: Instant,
    val durationSeconds: Long,
    val answers: Map<String, Answer>,
    val flags: List<RecordedFlag> = emptyList(),
    val questionSeconds: Map<String, Long> = emptyMap(),
)

/** Who produced a response. */
@Serializable
public enum class Source {
    /** An enumerator's phone. */
    @SerialName("enumerator")
    Enumerator,

    /** A respondent's own browser. */
    @SerialName("self")
    Self,
}

/**
 * A flag as stored with a response, including how the enumerator resolved it.
 *
 * @property confirmed true when the enumerator confirmed the answers as correct.
 * @property note the enumerator's explanation, required when [confirmed].
 */
@Serializable
public data class RecordedFlag(
    val ruleId: String,
    val severity: Severity,
    val message: String,
    val questionIds: List<String> = emptyList(),
    val confirmed: Boolean = false,
    val note: String? = null,
) {
    public companion object {
        /** Records [flag] together with its confirmation [note], if any. */
        public fun of(flag: Flag, note: String?): RecordedFlag = RecordedFlag(
            ruleId = flag.id,
            severity = flag.severity,
            message = flag.message,
            questionIds = flag.questionIds,
            confirmed = note != null,
            note = note,
        )
    }
}
