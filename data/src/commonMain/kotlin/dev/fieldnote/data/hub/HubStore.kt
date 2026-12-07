package dev.fieldnote.data.hub

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import dev.fieldnote.data.hub.db.HubDatabase
import dev.fieldnote.engine.FieldnoteJson
import dev.fieldnote.engine.Ids
import dev.fieldnote.engine.design.SurveyValidator
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.record.FlagReview
import dev.fieldnote.engine.record.ResponseRecord
import dev.fieldnote.engine.record.ReviewDecision
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import dev.fieldnote.data.hub.db.Device as DeviceRow

/**
 * Everything stored on the researcher's laptop: surveys and their published versions, paired
 * devices, one-time pairing tokens, every response version received, flag reviews and settings.
 */
@Suppress("TooManyFunctions")
public class HubStore(
    private val database: HubDatabase,
    private val io: CoroutineContext,
    private val clock: Clock,
    private val pairingTokenLifetime: Duration = DEFAULT_TOKEN_LIFETIME,
) {
    private val surveyQueries = database.hubSurveyQueries
    private val deviceQueries = database.deviceQueries
    private val responseQueries = database.hubResponseQueries
    private val settingQueries = database.settingQueries

    /** All surveys, most recently edited first. */
    public val surveys: Flow<List<HubSurveySummary>> = surveyQueries.selectAll().asFlow().mapToList(io).map { rows ->
        rows.map { HubSurveySummary(it.id, it.title, it.published_version?.toInt(), Instant.parse(it.updated_at)) }
    }

    /** All paired devices, including revoked ones. */
    public val devices: Flow<List<Device>> = deviceQueries.selectAll().asFlow().mapToList(io).map { rows ->
        rows.map { it.toDevice() }
    }

    /** Every flag review. */
    public val reviews: Flow<List<FlagReview>> = responseQueries.selectReviews().asFlow().mapToList(io).map { rows ->
        rows.mapNotNull { row ->
            ReviewDecision.fromCode(row.decision)?.let {
                FlagReview(row.response_id, row.rule_id, it, row.note, Instant.parse(row.reviewed_at))
            }
        }
    }

    /** All response versions of [surveyId], oldest first. */
    public fun responses(surveyId: String): Flow<List<ResponseRecord>> =
        responseQueries.selectForSurvey(surveyId).asFlow().mapToList(io).map { rows -> rows.map(::decodeRecord) }

    /** Observes the setting stored under [key]. */
    public fun setting(key: String): Flow<String?> = settingQueries.select(key).asFlow().mapToOneOrNull(io)

    /** Returns the working copy of a survey. */
    public suspend fun workingCopy(id: String): Survey? = withContext(io) {
        surveyQueries.selectById(id).executeAsOneOrNull()?.let { decodeSurvey(it.working_json) }
    }

    /** Saves the working copy of a survey; phones only see it once published. */
    public suspend fun saveWorkingCopy(survey: Survey): Unit = withContext(io) {
        database.transaction { saveWorking(survey, clock.now().toString()) }
    }

    private fun saveWorking(survey: Survey, now: String) {
        val json = encodeSurvey(survey)
        surveyQueries.insertWorkingIfAbsent(survey.id, survey.title, json, now)
        surveyQueries.updateWorking(title = survey.title, json = json, updatedAt = now, id = survey.id)
    }

    /** Publishes the working copy of [id] as a new version, if it has no design errors. */
    public suspend fun publish(id: String): PublishResult = withContext(io) {
        val row = surveyQueries.selectById(id).executeAsOneOrNull() ?: return@withContext PublishResult.NotFound
        val working = decodeSurvey(row.working_json)
        val errors = SurveyValidator.validate(working).filter { it.isError }
        if (errors.isNotEmpty()) {
            return@withContext PublishResult.Invalid(
                errors.map { "${it.location}: ${it.message}" }
            )
        }
        val version = (row.published_version?.toInt() ?: 0) + 1
        val published = working.copy(version = version)
        val now = clock.now().toString()
        database.transaction {
            surveyQueries.insertVersion(id, version.toLong(), encodeSurvey(published), now)
            surveyQueries.setPublishedVersion(version.toLong(), id)
            saveWorking(published, now)
        }
        PublishResult.Published(version)
    }

    /** Deletes a survey with all its versions and responses. */
    public suspend fun deleteSurvey(id: String): Unit = withContext(io) {
        database.transaction {
            surveyQueries.delete(id)
            surveyQueries.deleteVersions(id)
            responseQueries.deleteForSurvey(id)
        }
    }

    /** The current published version of every published survey. */
    public suspend fun publishedSurveys(): List<Survey> = withContext(io) {
        surveyQueries.selectPublished().executeAsList().map(::decodeSurvey)
    }

    /** A specific published version, used to interpret older responses. */
    public suspend fun surveyVersion(id: String, version: Int): Survey? = withContext(io) {
        surveyQueries.selectVersion(id, version.toLong()).executeAsOneOrNull()?.let(::decodeSurvey)
    }

    /** Creates a fresh one-time pairing token, invalidating older unused ones. */
    public suspend fun newPairingToken(): String = withContext(io) {
        val token = Ids.newToken()
        database.transaction {
            deviceQueries.clearPairingTokens()
            deviceQueries.insertPairingToken(token, clock.now().toString())
        }
        token
    }

    /** Consumes [pairingToken] and registers a device; returns the device token, or `null` if the code is invalid. */
    public suspend fun pairDevice(
        pairingToken: String,
        deviceName: String,
        enumeratorName: String
    ): Pair<Device, String>? =
        withContext(io) {
            database.transactionWithResult {
                val stored = deviceQueries.selectPairingToken(pairingToken).executeAsOneOrNull()
                    ?: return@transactionWithResult null
                deviceQueries.deletePairingToken(pairingToken)
                val now = clock.now()
                if (now - Instant.parse(stored.created_at) > pairingTokenLifetime) return@transactionWithResult null
                val deviceToken = Ids.newToken()
                val device = Device(Ids.newId(), deviceName, enumeratorName, now, null, revoked = false)
                deviceQueries.insert(device.id, deviceToken, deviceName, enumeratorName, now.toString())
                device to deviceToken
            }
        }

    /** Returns the active (not revoked) device using [token]. */
    public suspend fun deviceByToken(token: String): Device? = withContext(io) {
        deviceQueries.selectActiveByToken(token).executeAsOneOrNull()?.toDevice()
    }

    /** Revokes a device; its token is rejected from now on. */
    public suspend fun revokeDevice(id: String): Unit = withContext(io) { deviceQueries.revoke(id) }

    /** Records that [deviceId] synced just now. */
    public suspend fun touchSync(deviceId: String): Unit = withContext(io) {
        deviceQueries.touchSync(clock.now().toString(), deviceId)
    }

    /** Stores records, ignoring ids already present, and returns all their ids as accepted. */
    public suspend fun storeResponses(records: List<ResponseRecord>): List<String> = withContext(io) {
        val now = clock.now().toString()
        database.transaction {
            records.forEach { record ->
                responseQueries.insertOrIgnore(
                    id = record.id,
                    response_id = record.responseId,
                    revision = record.revision.toLong(),
                    survey_id = record.surveyId,
                    survey_version = record.surveyVersion.toLong(),
                    device_id = record.deviceId,
                    collector = record.collector,
                    source = record.source.name.lowercase(),
                    outcome = record.outcome.name.lowercase(),
                    completed_at = record.completedAt.toString(),
                    flag_count = record.flags.size.toLong(),
                    json = FieldnoteJson.encodeToString(ResponseRecord.serializer(), record),
                    received_at = now,
                )
            }
        }
        records.map { it.id }
    }

    /** Total number of response versions stored. */
    public suspend fun responseCount(): Long = withContext(io) { responseQueries.countAll().executeAsOne() }

    /** Saves the researcher's decision about a flag. */
    public suspend fun saveReview(review: FlagReview): Unit = withContext(io) {
        responseQueries.saveReview(
            review.responseId,
            review.ruleId,
            review.decision.code,
            review.note,
            review.reviewedAt.toString(),
        )
    }

    /** Reads a setting. */
    public suspend fun readSetting(key: String): String? = withContext(io) {
        settingQueries.select(key).executeAsOneOrNull()
    }

    /** Writes a setting, or removes it when [value] is `null`. */
    public suspend fun writeSetting(key: String, value: String?): Unit = withContext(io) {
        if (value == null) settingQueries.delete(key) else settingQueries.save(key, value)
    }

    private fun DeviceRow.toDevice() = Device(
        id = id,
        deviceName = device_name,
        enumeratorName = enumerator_name,
        pairedAt = Instant.parse(paired_at),
        lastSyncAt = last_sync_at?.let(Instant::parse),
        revoked = revoked != 0L,
    )

    private fun encodeSurvey(survey: Survey) = FieldnoteJson.encodeToString(Survey.serializer(), survey)

    private fun decodeSurvey(json: String) = FieldnoteJson.decodeFromString(Survey.serializer(), json)

    private fun decodeRecord(json: String) = FieldnoteJson.decodeFromString(ResponseRecord.serializer(), json)

    public companion object {
        /** A pairing QR code stays valid for 30 minutes. */
        public val DEFAULT_TOKEN_LIFETIME: Duration = 30.minutes

        /** Setting: id of the survey open for self-fill, absent when self-fill is closed. */
        public const val SELF_FILL_SURVEY: String = "self_fill_survey"

        /** Setting: the LAN address chosen by the researcher when several are available. */
        public const val PREFERRED_ADDRESS: String = "preferred_address"
    }
}
