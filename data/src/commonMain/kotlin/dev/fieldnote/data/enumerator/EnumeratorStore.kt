package dev.fieldnote.data.enumerator

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import app.cash.sqldelight.coroutines.mapToOneOrNull
import dev.fieldnote.data.enumerator.db.EnumeratorDatabase
import dev.fieldnote.engine.FieldnoteJson
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.record.ResponseRecord
import dev.fieldnote.engine.session.Outcome
import dev.fieldnote.engine.session.SessionSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.Instant
import dev.fieldnote.data.enumerator.db.Draft as DraftRow
import dev.fieldnote.data.enumerator.db.Pairing as PairingRow
import dev.fieldnote.data.enumerator.db.Response as ResponseRow

/**
 * Everything the enumerator's phone stores: its pairing, downloaded surveys, drafts and
 * finished interviews. Finished interviews are append-only; only their sync time changes.
 *
 * @param io the context database work runs on, such as `Dispatchers.IO`.
 */
@Suppress("TooManyFunctions")
public class EnumeratorStore(
    private val database: EnumeratorDatabase,
    private val io: CoroutineContext,
) {
    private val pairingQueries = database.pairingQueries
    private val surveyQueries = database.surveyQueries
    private val draftQueries = database.draftQueries
    private val responseQueries = database.responseQueries

    /** The current pairing, or `null` when the phone is not paired. */
    public val pairing: Flow<Pairing?> = pairingQueries.select().asFlow().mapToOneOrNull(io).map { it?.toPairing() }

    /** The latest version of every downloaded survey. */
    public val surveys: Flow<List<Survey>> = surveyQueries.selectLatest().asFlow().mapToList(io).map { rows ->
        rows.map { decodeSurvey(it.json) }
    }

    /** Interviews in progress, most recently changed first. */
    public val drafts: Flow<List<Draft>> = draftQueries.selectAll().asFlow().mapToList(io).map { rows ->
        rows.map { it.toDraft() }
    }

    /** Finished interviews (latest revision of each), most recent first. */
    public val interviews: Flow<List<InterviewSummary>> =
        responseQueries.selectLatestRevisions().asFlow().mapToList(io).map { rows -> rows.map { it.toSummary() } }

    /** How many finished interview versions still have to be sent to the laptop. */
    public val pendingCount: Flow<Long> = responseQueries.countUnsynced().asFlow().mapToOne(io)

    /** Returns the current pairing. */
    public suspend fun currentPairing(): Pairing? = withContext(io) {
        pairingQueries.select().executeAsOneOrNull()?.toPairing()
    }

    /** Stores a new pairing, replacing any previous one. */
    public suspend fun savePairing(pairing: Pairing): Unit = withContext(io) {
        pairingQueries.save(
            base_url = pairing.baseUrl,
            device_id = pairing.deviceId,
            device_token = pairing.deviceToken,
            enumerator_name = pairing.enumeratorName,
            hub_name = pairing.hubName,
            paired_at = pairing.pairedAt.toString(),
        )
    }

    /** Records a successful sync. */
    public suspend fun recordSync(at: Instant): Unit = withContext(io) { pairingQueries.updateLastSync(at.toString()) }

    /** Forgets the pairing and downloaded surveys. Finished interviews and drafts are kept. */
    public suspend fun unpair(): Unit = withContext(io) {
        database.transaction {
            pairingQueries.clear()
        }
    }

    /** Stores downloaded surveys; existing versions are replaced with identical content. */
    public suspend fun saveSurveys(surveys: List<Survey>, at: Instant): Unit = withContext(io) {
        database.transaction {
            surveys.forEach { survey ->
                surveyQueries.save(
                    id = survey.id,
                    version = survey.version.toLong(),
                    title = survey.title,
                    json = FieldnoteJson.encodeToString(Survey.serializer(), survey),
                    downloaded_at = at.toString(),
                )
            }
        }
    }

    /** Returns a specific survey version, used to resume drafts and edits. */
    public suspend fun survey(id: String, version: Int): Survey? = withContext(io) {
        surveyQueries.selectVersion(id, version.toLong()).executeAsOneOrNull()?.let { decodeSurvey(it.json) }
    }

    /** Saves a draft, replacing its previous state. */
    public suspend fun saveDraft(draft: Draft): Unit = withContext(io) {
        draftQueries.save(
            id = draft.id,
            survey_id = draft.surveyId,
            survey_version = draft.surveyVersion.toLong(),
            edit_of = draft.editOf,
            label = draft.label,
            snapshot = FieldnoteJson.encodeToString(SessionSnapshot.serializer(), draft.snapshot),
            updated_at = draft.updatedAt.toString(),
        )
    }

    /** Returns the draft with [id]. */
    public suspend fun draft(id: String): Draft? = withContext(io) {
        draftQueries.selectById(id).executeAsOneOrNull()?.toDraft()
    }

    /** Deletes a draft the enumerator discarded. */
    public suspend fun deleteDraft(id: String): Unit = withContext(io) { draftQueries.delete(id) }

    /**
     * Stores a finished interview and removes its draft in one transaction, so an interview is
     * never both a draft and a finished record.
     */
    public suspend fun finish(draftId: String, record: ResponseRecord, label: String): Unit = withContext(io) {
        database.transaction {
            responseQueries.insert(
                id = record.id,
                response_id = record.responseId,
                revision = record.revision.toLong(),
                survey_id = record.surveyId,
                survey_version = record.surveyVersion.toLong(),
                respondent_label = label,
                outcome = record.outcome.name.lowercase(),
                flag_count = record.flags.size.toLong(),
                completed_at = record.completedAt.toString(),
                json = FieldnoteJson.encodeToString(ResponseRecord.serializer(), record),
            )
            draftQueries.delete(draftId)
        }
    }

    /** Returns the finished record version with [id]. */
    public suspend fun record(id: String): ResponseRecord? = withContext(io) {
        responseQueries.selectById(id).executeAsOneOrNull()?.let { decodeRecord(it.json) }
    }

    /** Returns up to [limit] records not yet accepted by the laptop, oldest first. */
    public suspend fun unsynced(limit: Int): List<ResponseRecord> = withContext(io) {
        responseQueries.selectUnsynced(limit.toLong()).executeAsList().map { decodeRecord(it.json) }
    }

    /** Marks records as accepted by the laptop. */
    public suspend fun markSynced(ids: Collection<String>, at: Instant): Unit = withContext(io) {
        if (ids.isNotEmpty()) responseQueries.markSynced(at.toString(), ids)
    }

    /** Respondent ids already used for [surveyId], except those of the interview being edited. */
    public suspend fun knownRespondentIds(surveyId: String, exceptResponseId: String?): Set<String> = withContext(io) {
        responseQueries.respondentLabels(surveyId, exceptResponseId.orEmpty()).executeAsList().toSet()
    }

    private fun PairingRow.toPairing() = Pairing(
        baseUrl = base_url,
        deviceId = device_id,
        deviceToken = device_token,
        enumeratorName = enumerator_name,
        hubName = hub_name,
        pairedAt = Instant.parse(paired_at),
        lastSyncAt = last_sync_at?.let(Instant::parse),
    )

    private fun DraftRow.toDraft() = Draft(
        id = id,
        surveyId = survey_id,
        surveyVersion = survey_version.toInt(),
        editOf = edit_of,
        label = label,
        snapshot = FieldnoteJson.decodeFromString(SessionSnapshot.serializer(), snapshot),
        updatedAt = Instant.parse(updated_at),
    )

    private fun ResponseRow.toSummary() = InterviewSummary(
        id = id,
        responseId = response_id,
        revision = revision.toInt(),
        surveyId = survey_id,
        label = respondent_label,
        outcome = if (outcome == "refused") Outcome.Refused else Outcome.Completed,
        flagCount = flag_count.toInt(),
        completedAt = Instant.parse(completed_at),
        syncedAt = synced_at?.let(Instant::parse),
    )

    private fun decodeSurvey(json: String): Survey = FieldnoteJson.decodeFromString(Survey.serializer(), json)

    private fun decodeRecord(json: String): ResponseRecord = FieldnoteJson.decodeFromString(
        ResponseRecord.serializer(),
        json
    )
}
