package dev.fieldnote.data

import dev.fieldnote.data.enumerator.EnumeratorStore
import dev.fieldnote.data.hub.HubResult
import dev.fieldnote.data.hub.HubService
import dev.fieldnote.data.hub.HubStore
import dev.fieldnote.data.sync.ApiResult
import dev.fieldnote.data.sync.HubClient
import dev.fieldnote.data.sync.SyncError
import dev.fieldnote.data.sync.SyncProgress
import dev.fieldnote.data.sync.Syncer
import dev.fieldnote.engine.FieldnoteJson
import dev.fieldnote.engine.sync.ApiError
import dev.fieldnote.engine.sync.PairRequest
import dev.fieldnote.engine.sync.PairingLink
import dev.fieldnote.engine.sync.SyncApi
import dev.fieldnote.engine.sync.UploadBatch
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.KSerializer
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Runs the phone's sync logic against a real in-memory hub, with HTTP replaced by a mock engine. */
class SyncerTest {
    private val clock = TestClock()
    private val hubStore = HubStore(JvmDatabases.inMemoryHub(), Dispatchers.IO, clock)
    private val hub = HubService(hubStore, "Lab laptop")
    private val phone = EnumeratorStore(JvmDatabases.inMemoryEnumerator(), Dispatchers.IO)
    private var offline = false
    private var uploadCalls = 0
    private var failUploadAfter = Int.MAX_VALUE

    private val engine = MockEngine { request ->
        if (offline) throw IOException("Network is unreachable")
        val body = request.body.toByteArray().decodeToString()
        val auth = request.headers[SyncApi.AUTHORIZATION]
        val result: Pair<HttpStatusCode, String> = when (request.url.encodedPath) {
            SyncApi.PAIR -> reply(hub.pair(decode(PairRequest.serializer(), body)), PairResponseSerializer)
            SyncApi.SURVEYS -> hub.authenticate(auth)?.let {
                HttpStatusCode.OK to encode(dev.fieldnote.engine.sync.SurveyList.serializer(), hub.surveys(it))
            } ?: unauthorized()
            SyncApi.RESPONSES -> {
                uploadCalls++
                if (uploadCalls > failUploadAfter) throw IOException("Connection reset")
                hub.authenticate(auth)?.let { reply(hub.upload(it, decode(UploadBatch.serializer(), body)), UploadSerializer) }
                    ?: unauthorized()
            }
            else -> HttpStatusCode.NotFound to "{}"
        }
        respond(result.second, result.first, headersOf(HttpHeaders.ContentType, "application/json"))
    }
    private val client = HubClient(HttpClient(engine) { install(ContentNegotiation) { json(FieldnoteJson) } })
    private val syncer = Syncer(phone, client, clock)

    private fun <T> reply(result: HubResult<T>, serializer: KSerializer<T>): Pair<HttpStatusCode, String> = when (result) {
        is HubResult.Ok -> HttpStatusCode.OK to encode(serializer, result.value)
        is HubResult.Error -> (if (result.kind == HubResult.Kind.Unauthorized) HttpStatusCode.Unauthorized else HttpStatusCode.BadRequest) to
            encode(ApiError.serializer(), ApiError(result.message))
    }

    private fun unauthorized() = HttpStatusCode.Unauthorized to encode(ApiError.serializer(), ApiError("Unknown device"))

    private fun <T> encode(serializer: KSerializer<T>, value: T) = FieldnoteJson.encodeToString(serializer, value)

    private fun <T> decode(serializer: KSerializer<T>, text: String) = FieldnoteJson.decodeFromString(serializer, text)

    private suspend fun pairPhone(): String {
        hubStore.saveWorkingCopy(TestData.survey)
        hubStore.publish(TestData.survey.id)
        val link = PairingLink("http://hub.local:8080", hubStore.newPairingToken())
        val pairing =
            assertIs<ApiResult.Success<dev.fieldnote.data.enumerator.Pairing>>(syncer.pair(link, " Ama ", "Pixel"))
        assertEquals("Ama", pairing.value.enumeratorName)
        return pairing.value.deviceId
    }

    private suspend fun recordInterviews(deviceId: String, count: Int) {
        val survey = phone.surveys.first().single()
        repeat(count) { index ->
            val record = TestData.completedRecord(survey, deviceId = deviceId, respondentId = "H-$index")
            phone.finish("draft-$index", record, "H-$index")
        }
    }

    @Test
    fun pairingDownloadsSurveys() = runTest {
        pairPhone()
        assertEquals(listOf(TestData.survey.title), phone.surveys.first().map { it.title })
        assertEquals("Lab laptop", phone.currentPairing()?.hubName)
        assertEquals(clock.now, phone.currentPairing()?.lastSyncAt)
    }

    @Test
    fun reusedPairingCodeGivesAClearError() = runTest {
        hubStore.saveWorkingCopy(TestData.survey)
        hubStore.publish(TestData.survey.id)
        val link = PairingLink("http://hub.local:8080", hubStore.newPairingToken())
        syncer.pair(link, "Ama", "Pixel")
        val again = assertIs<ApiResult.Failure>(syncer.pair(link, "Kofi", "Galaxy"))
        assertEquals(SyncError.PairingCodeInvalid, again.error)
    }

    @Test
    fun syncUploadsInBatchesOfFifty() = runTest {
        val deviceId = pairPhone()
        recordInterviews(deviceId, 120)
        val progress = syncer.sync().toList()
        val done = assertIs<SyncProgress.Done>(progress.last())
        assertEquals(120, done.uploaded)
        assertEquals(3, uploadCalls)
        assertEquals(0L, phone.pendingCount.first())
        assertEquals(120L, hubStore.responseCount())
        assertTrue(progress.contains(SyncProgress.Uploading(100, 120)))
        assertTrue(phone.currentPairing()?.lastSyncAt != null)
    }

    @Test
    fun interruptedSyncResumesWithoutDuplicates() = runTest {
        val deviceId = pairPhone()
        recordInterviews(deviceId, 120)
        failUploadAfter = 1
        val failed = assertIs<SyncProgress.Failed>(syncer.sync().toList().last())
        assertEquals(SyncError.Unreachable, failed.error)
        assertEquals(50, failed.uploaded)
        assertEquals(70L, phone.pendingCount.first())

        failUploadAfter = Int.MAX_VALUE
        assertIs<SyncProgress.Done>(syncer.sync().toList().last())
        assertEquals(0L, phone.pendingCount.first())
        assertEquals(120L, hubStore.responseCount())
    }

    @Test
    fun offlineLaptopGivesAClearMessage() = runTest {
        pairPhone()
        offline = true
        val failed = assertIs<SyncProgress.Failed>(syncer.sync().toList().last())
        assertTrue(failed.error.message.startsWith("Laptop not reachable: are you on its Wi-Fi"))
    }

    @Test
    fun revokedPhoneIsTold() = runTest {
        val deviceId = pairPhone()
        hubStore.revokeDevice(deviceId)
        recordInterviews(deviceId, 1)
        val failed = assertIs<SyncProgress.Failed>(syncer.sync().toList().last())
        assertEquals(SyncError.NotAuthorized, failed.error)
        assertEquals(1L, phone.pendingCount.first())
    }

    @Test
    fun unpairedPhoneCannotSync() = runTest {
        assertEquals(SyncError.NotPaired, assertIs<SyncProgress.Failed>(syncer.sync().toList().last()).error)
    }

    @Test
    fun rejectedRecordsDoNotLoopForever() = runTest {
        pairPhone()
        val survey = phone.surveys.first().single()
        phone.finish("x", TestData.completedRecord(survey, deviceId = "other-device"), "H-9")
        val done = assertIs<SyncProgress.Done>(syncer.sync().toList().last())
        assertEquals(0, done.uploaded)
        assertEquals(1, done.rejected.size)
        assertEquals(1L, phone.pendingCount.first())
    }

    private companion object {
        val PairResponseSerializer = dev.fieldnote.engine.sync.PairResponse.serializer()
        val UploadSerializer = dev.fieldnote.engine.sync.UploadResult.serializer()
    }
}
