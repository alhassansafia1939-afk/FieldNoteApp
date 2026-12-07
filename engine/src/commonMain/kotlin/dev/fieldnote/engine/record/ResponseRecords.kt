package dev.fieldnote.engine.record

import dev.fieldnote.engine.session.Outcome
import dev.fieldnote.engine.session.Position
import dev.fieldnote.engine.session.SurveySession
import kotlin.time.Instant

/** Identifies who and what produced a record; see [ResponseRecords.fromSession]. */
public data class RecordOrigin(
    val deviceId: String,
    val collector: String,
    val source: Source,
)

/** Builds [ResponseRecord]s from finished sessions. */
public object ResponseRecords {
    private const val MILLIS_PER_SECOND = 1000L

    /**
     * Creates the record of a finished [session].
     *
     * Only answers to questions that still apply are kept, and every flag that fires is stored
     * with its confirmation note, plus the built-in speed check.
     *
     * @param id the id of this record version.
     * @param previous the record being edited, if this is a new version of an earlier interview.
     * @return the record, or `null` if the session is not finished.
     */
    public fun fromSession(
        session: SurveySession,
        id: String,
        origin: RecordOrigin,
        now: Instant,
        previous: ResponseRecord? = null,
    ): ResponseRecord? {
        val outcome = (session.position as? Position.Finished)?.outcome ?: return null
        val flags = if (outcome == Outcome.Completed) {
            session.flags.map { RecordedFlag.of(it, session.confirmationNote(it)) } +
                listOfNotNull(session.speedFlag()?.let { RecordedFlag.of(it, null) })
        } else {
            emptyList()
        }
        val timings = session.questionTimings(now)
        return ResponseRecord(
            id = id,
            responseId = previous?.responseId ?: id,
            revision = (previous?.revision ?: 0) + 1,
            surveyId = session.survey.id,
            surveyVersion = session.survey.version,
            deviceId = origin.deviceId,
            collector = origin.collector,
            source = origin.source,
            outcome = outcome,
            startedAt = previous?.startedAt ?: session.startedAt,
            completedAt = session.finishedAt ?: now,
            durationSeconds = timings.values.sum() / MILLIS_PER_SECOND,
            answers = if (outcome == Outcome.Completed) session.evaluation.relevantAnswers else session.answers,
            flags = flags,
            questionSeconds = timings.mapValues { it.value / MILLIS_PER_SECOND },
        )
    }

    /** Keeps only the latest revision of each interview, the default view everywhere. */
    public fun latestRevisions(records: List<ResponseRecord>): List<ResponseRecord> =
        records.groupBy { it.responseId }
            .map { (_, versions) -> versions.maxBy { it.revision } }
            .sortedBy { it.completedAt }
}
