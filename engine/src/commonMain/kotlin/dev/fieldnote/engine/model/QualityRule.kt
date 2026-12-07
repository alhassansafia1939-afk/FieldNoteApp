package dev.fieldnote.engine.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A cross-question check that raises a flag while the interview is still in progress.
 *
 * The rule fires when [condition] evaluates to true. The [message] may contain
 * `{question_id}` placeholders, replaced by the current answers when shown.
 */
@Serializable
public data class QualityRule(
    val id: String,
    val condition: String,
    val message: String,
    val severity: Severity = Severity.Warning,
    val aiGenerated: Boolean = false,
)

/** How serious a flag is. Both must be resolved during an interview; errors sort first on the dashboard. */
@Serializable
public enum class Severity {
    @SerialName("warning")
    Warning,

    @SerialName("error")
    Error,
}
