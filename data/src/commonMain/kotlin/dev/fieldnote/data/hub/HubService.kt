package dev.fieldnote.data.hub

import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.quality.BuiltInChecks
import dev.fieldnote.engine.record.RecordedFlag
import dev.fieldnote.engine.record.ResponseRecord
import dev.fieldnote.engine.record.Source
import dev.fieldnote.engine.session.Outcome
import dev.fieldnote.engine.session.SurveyEvaluator
import dev.fieldnote.engine.sync.PairRequest
import dev.fieldnote.engine.sync.PairResponse
import dev.fieldnote.engine.sync.Rejection
import dev.fieldnote.engine.sync.SelfFillSubmission
import dev.fieldnote.engine.sync.SurveyList
import dev.fieldnote.engine.sync.SyncApi
import dev.fieldnote.engine.sync.UploadBatch
import dev.fieldnote.engine.sync.UploadResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlin.time.Duration.Companion.seconds

/** The result of a hub operation, mapped to an HTTP status by the server. */
public sealed interface HubResult<out T> {
    /** The operation succeeded. */
    public data class Ok<T>(val value: T) : HubResult<T>

    /** The operation failed with [kind] and a [message] for the client. */
    public data class Error(val kind: Kind, val message: String) : HubResult<Nothing>

    /** Kinds of failures. */
    public enum class Kind { BadRequest, Unauthorized, NotFound }
}

/**
 * The hub's API logic, independent of HTTP: pairing, survey download, idempotent uploads and
 * self-fill submissions. The server only translates requests and results.
 */
public class HubService(
    private val store: HubStore,
    private val hubName: String,
) {
    /** The survey currently open for self-fill, observed by the researcher's screens. */
    public val selfFillSurveyId: Flow<String?> = store.setting(HubStore.SELF_FILL_SURVEY)

    /** Combined view used by the team screen. */
    public val devices: Flow<List<Device>> = store.devices.combine(selfFillSurveyId) { devices, _ -> devices }

    /** Pairs a device using a one-time token. */
    public suspend fun pair(request: PairRequest): HubResult<PairResponse> {
        val name = request.enumeratorName.trim()
        if (name.isEmpty()) return HubResult.Error(HubResult.Kind.BadRequest, "Enter your name before pairing.")
        val (device, token) = store.pairDevice(request.pairingToken, request.deviceName.trim(), name)
            ?: return HubResult.Error(HubResult.Kind.Unauthorized, "This pairing code was already used or has expired.")
        return HubResult.Ok(PairResponse(device.id, token, hubName))
    }

    /** Returns the active device for an `Authorization` header value, or `null`. */
    public suspend fun authenticate(authorization: String?): Device? {
        val token = authorization?.removePrefix(BEARER)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return store.deviceByToken(token)
    }

    /** The published surveys, for a device that just authenticated. */
    public suspend fun surveys(device: Device): SurveyList {
        store.touchSync(device.id)
        return SurveyList(store.publishedSurveys())
    }

    /** Stores a batch from [device]. Records already stored count as accepted, so retries are safe. */
    public suspend fun upload(device: Device, batch: UploadBatch): HubResult<UploadResult> {
        if (batch.records.size > SyncApi.MAX_BATCH_SIZE) {
            return HubResult.Error(
                HubResult.Kind.BadRequest,
                "Send at most ${SyncApi.MAX_BATCH_SIZE} responses at once."
            )
        }
        val rejected = mutableListOf<Rejection>()
        val valid = batch.records.filter { record ->
            val reason = when {
                record.deviceId != device.id -> "Response ${record.id} was recorded on another device"
                record.source != Source.Enumerator -> "Response ${record.id} is not an enumerator response"
                store.surveyVersion(record.surveyId, record.surveyVersion) == null ->
                    "Response ${record.id} belongs to an unknown survey version"
                else -> null
            }
            reason?.let { rejected += Rejection(record.id, it) }
            reason == null
        }
        val accepted = store.storeResponses(valid)
        store.touchSync(device.id)
        return HubResult.Ok(UploadResult(accepted, rejected))
    }

    /** The survey open for self-fill, or `null` when self-fill is closed. */
    public suspend fun selfFillSurvey(): Survey? {
        val id = store.readSetting(HubStore.SELF_FILL_SURVEY) ?: return null
        return store.publishedSurveys().firstOrNull { it.id == id }
    }

    /** Opens [surveyId] for self-fill, or closes self-fill when `null`. */
    public suspend fun setSelfFillSurvey(surveyId: String?) {
        store.writeSetting(HubStore.SELF_FILL_SURVEY, surveyId)
    }

    /**
     * Accepts a self-filled response. The answers are re-checked with the same engine the browser
     * used, and the quality flags are recomputed here, so the dashboard never depends on the browser.
     */
    public suspend fun submitSelfFill(submission: SelfFillSubmission): HubResult<UploadResult> {
        val survey = selfFillSurvey()
            ?: return HubResult.Error(HubResult.Kind.NotFound, "This survey is no longer open. Thank you for your time.")
        val record = submission.record
        val problem = when {
            record.surveyId != survey.id || record.surveyVersion != survey.version ->
                "This form is out of date. Reload the page and try again."
            record.source != Source.Self -> "Only self-filled responses can be submitted here."
            else -> null
        }
        if (problem != null) return HubResult.Error(HubResult.Kind.BadRequest, problem)
        val checked = recheck(survey, record) ?: return HubResult.Error(
            HubResult.Kind.BadRequest,
            "Some answers are missing or invalid. Please review the form.",
        )
        return HubResult.Ok(UploadResult(store.storeResponses(listOf(checked))))
    }

    private fun recheck(survey: Survey, record: ResponseRecord): ResponseRecord? {
        val evaluation = SurveyEvaluator(survey).evaluate(record.answers)
        if (record.outcome == Outcome.Completed && evaluation.problems.isNotEmpty()) return null
        if (record.outcome == Outcome.Refused) return record.copy(flags = emptyList(), collector = SELF_FILL_COLLECTOR)
        val flags = evaluation.flags.map { RecordedFlag.of(it, null) } +
            listOfNotNull(BuiltInChecks.tooFast(survey, record.durationSeconds.seconds)?.let { RecordedFlag.of(it, null) })
        return record.copy(answers = evaluation.relevantAnswers, flags = flags, collector = SELF_FILL_COLLECTOR)
    }

    public companion object {
        private const val BEARER = "Bearer "

        /** The collector name shown for self-filled responses. */
        public const val SELF_FILL_COLLECTOR: String = "Self-fill"
    }
}
