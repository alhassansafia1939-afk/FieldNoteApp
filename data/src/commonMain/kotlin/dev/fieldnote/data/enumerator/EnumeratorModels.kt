package dev.fieldnote.data.enumerator

import dev.fieldnote.engine.session.Outcome
import dev.fieldnote.engine.session.SessionSnapshot
import kotlin.time.Instant

/** The laptop hub this phone is paired with, and the credentials it uses on every request. */
public data class Pairing(
    val baseUrl: String,
    val deviceId: String,
    val deviceToken: String,
    val enumeratorName: String,
    val hubName: String,
    val pairedAt: Instant,
    val lastSyncAt: Instant?,
)

/**
 * An interview in progress.
 *
 * @property editOf the id of the completed record this draft edits, if any.
 * @property label a short description for lists, usually the respondent id.
 */
public data class Draft(
    val id: String,
    val surveyId: String,
    val surveyVersion: Int,
    val editOf: String?,
    val label: String,
    val snapshot: SessionSnapshot,
    val updatedAt: Instant,
)

/** A finished interview as shown in lists: its latest revision only. */
public data class InterviewSummary(
    val id: String,
    val responseId: String,
    val revision: Int,
    val surveyId: String,
    val label: String,
    val outcome: Outcome,
    val flagCount: Int,
    val completedAt: Instant,
    val syncedAt: Instant?,
)
