package dev.fieldnote.data.sync

import dev.fieldnote.data.enumerator.EnumeratorStore
import dev.fieldnote.data.enumerator.Pairing
import dev.fieldnote.engine.sync.PairRequest
import dev.fieldnote.engine.sync.PairingLink
import dev.fieldnote.engine.sync.SyncApi
import dev.fieldnote.engine.sync.UploadBatch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlin.time.Clock

/** Progress of a sync, emitted step by step for the sync screen. */
public sealed interface SyncProgress {
    /** Connecting to the laptop. */
    public data object Connecting : SyncProgress

    /** Sending responses; [sent] of [total] are done. */
    public data class Uploading(val sent: Int, val total: Int) : SyncProgress

    /** Fetching the latest surveys. */
    public data object DownloadingSurveys : SyncProgress

    /** Finished successfully. */
    public data class Done(val uploaded: Int, val surveys: Int, val rejected: List<String>) : SyncProgress

    /** Stopped because of [error]; responses already accepted stay marked as synced. */
    public data class Failed(val error: SyncError, val uploaded: Int) : SyncProgress
}

/**
 * Pairs the phone with the laptop and synchronizes it.
 *
 * Uploads go in batches of [SyncApi.MAX_BATCH_SIZE]. Each accepted batch is marked as synced
 * immediately, so an interrupted sync resumes where it stopped, and re-sending a record the
 * laptop already has is harmless.
 */
public class Syncer(
    private val store: EnumeratorStore,
    private val client: HubClient,
    private val clock: Clock,
) {
    /** Pairs using a scanned or typed [link], then downloads the surveys. */
    public suspend fun pair(link: PairingLink, enumeratorName: String, deviceName: String): ApiResult<Pairing> {
        val request = PairRequest(link.token, deviceName, enumeratorName.trim())
        val response = when (val result = client.pair(link.baseUrl, request)) {
            is ApiResult.Failure -> return result
            is ApiResult.Success -> result.value
        }
        val pairing = Pairing(
            baseUrl = link.baseUrl,
            deviceId = response.deviceId,
            deviceToken = response.deviceToken,
            enumeratorName = enumeratorName.trim(),
            hubName = response.hubName,
            pairedAt = clock.now(),
            lastSyncAt = null,
        )
        store.savePairing(pairing)
        return when (val surveys = downloadSurveys(pairing)) {
            is ApiResult.Failure -> surveys
            is ApiResult.Success -> {
                store.recordSync(clock.now())
                ApiResult.Success(pairing)
            }
        }
    }

    /** Uploads pending responses, then refreshes surveys, reporting progress as it goes. */
    public fun sync(): Flow<SyncProgress> = flow {
        emit(SyncProgress.Connecting)
        val pairing = store.currentPairing()
        if (pairing == null) {
            emit(SyncProgress.Failed(SyncError.NotPaired, 0))
            return@flow
        }
        val total = countPending()
        var uploaded = 0
        val rejected = mutableListOf<String>()
        val refused = mutableSetOf<String>()
        while (true) {
            val batch = store.unsynced(SyncApi.MAX_BATCH_SIZE + refused.size).filter { it.id !in refused }
                .take(SyncApi.MAX_BATCH_SIZE)
            if (batch.isEmpty()) break
            emit(SyncProgress.Uploading(uploaded, total))
            when (val result = client.upload(pairing.baseUrl, pairing.deviceToken, UploadBatch(batch))) {
                is ApiResult.Failure -> {
                    emit(SyncProgress.Failed(result.error, uploaded))
                    return@flow
                }
                is ApiResult.Success -> {
                    store.markSynced(result.value.accepted, clock.now())
                    uploaded += result.value.accepted.size
                    result.value.rejected.forEach { rejected += it.reason }
                    refused += batch.map { it.id } - result.value.accepted.toSet()
                }
            }
        }
        emit(SyncProgress.Uploading(uploaded, total))
        emit(SyncProgress.DownloadingSurveys)
        when (val surveys = downloadSurveys(pairing)) {
            is ApiResult.Failure -> emit(SyncProgress.Failed(surveys.error, uploaded))
            is ApiResult.Success -> {
                store.recordSync(clock.now())
                emit(SyncProgress.Done(uploaded, surveys.value, rejected))
            }
        }
    }

    private suspend fun countPending(): Int = store.pendingCount.first().toInt()

    private suspend fun downloadSurveys(pairing: Pairing): ApiResult<Int> =
        when (val result = client.surveys(pairing.baseUrl, pairing.deviceToken)) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> {
                store.saveSurveys(result.value.surveys, clock.now())
                ApiResult.Success(result.value.surveys.size)
            }
        }
}
