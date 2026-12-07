package dev.fieldnote.server

import dev.fieldnote.data.JvmDatabases
import dev.fieldnote.data.hub.HubService
import dev.fieldnote.data.hub.HubStore
import dev.fieldnote.engine.FieldnoteJson
import dev.fieldnote.engine.Ids
import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.record.RecordOrigin
import dev.fieldnote.engine.record.ResponseRecord
import dev.fieldnote.engine.record.ResponseRecords
import dev.fieldnote.engine.record.Source
import dev.fieldnote.engine.session.SessionMode
import dev.fieldnote.engine.session.SurveySession
import dev.fieldnote.engine.sync.PairRequest
import dev.fieldnote.engine.sync.PairResponse
import dev.fieldnote.engine.sync.SelfFillSubmission
import dev.fieldnote.engine.sync.SurveyList
import dev.fieldnote.engine.sync.SyncApi
import dev.fieldnote.engine.sync.UploadBatch
import dev.fieldnote.engine.sync.UploadResult
import dev.fieldnote.engine.templates.SurveyTemplates
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

class ServerTest {
    private val store = HubStore(JvmDatabases.inMemoryHub(), Dispatchers.IO, Clock.System)
    private val hub = HubService(store, "Test laptop")
    private val survey = SurveyTemplates.sample()

    private fun withServer(block: suspend ApplicationTestBuilder.(HttpClient) -> Unit) = testApplication {
        application { fieldnoteModule(hub, webResources = "test-web") }
        val client = createClient { install(ContentNegotiation) { json(FieldnoteJson) } }
        runBlocking {
            store.saveWorkingCopy(survey)
            store.publish(survey.id)
        }
        block(client)
    }

    private suspend fun HttpClient.pair(): PairResponse {
        val token = store.newPairingToken()
        val response = post(SyncApi.PAIR) {
            contentType(ContentType.Application.Json)
            setBody(PairRequest(token, "Pixel 7", "Ama"))
        }
        assertEquals(HttpStatusCode.OK, response.status)
        return response.body()
    }

    private fun record(deviceId: String, source: Source = Source.Enumerator, version: Int = 1): ResponseRecord {
        val published = survey.copy(version = version)
        val mode = if (source == Source.Self) SessionMode.SelfFill else SessionMode.Enumerator
        var now = Clock.System.now()
        var session = SurveySession.start(published, mode, now)
        listOf(
            "consent" to Answer.Selected("yes"), "respondent_id" to Answer.Text("H-1"), "age" to Answer.Whole(40),
            "gender" to Answer.Selected("male"), "marital_status" to Answer.Selected("never_married"),
            "household_size" to Answer.Whole(3), "children_under_5" to Answer.Whole(0), "water_source" to Answer.Selected("piped"),
            "owns_phone" to Answer.Selected("no"), "sat_water" to Answer.Selected("1"), "sat_health" to Answer.Selected("2"),
            "sat_school" to Answer.Selected("3"), "sat_roads" to Answer.Selected("4"),
        ).forEach { (id, answer) -> session = session.answer(id, answer) }
        repeat(published.questions.size) {
            now += 20.seconds
            session = session.next(now)
        }
        session = session.complete(now)
        return requireNotNull(
            ResponseRecords.fromSession(session, Ids.newId(), RecordOrigin(deviceId, "Ama", source), now)
        )
    }

    @Test
    fun pairingIssuesATokenOnce() = withServer { client ->
        val token = store.newPairingToken()
        val request = PairRequest(token, "Pixel", "Ama")
        val first = client.post(SyncApi.PAIR) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        assertEquals(HttpStatusCode.OK, first.status)
        assertEquals("Test laptop", first.body<PairResponse>().hubName)
        val second = client.post(SyncApi.PAIR) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        assertEquals(HttpStatusCode.Unauthorized, second.status)
    }

    @Test
    fun unknownAndRevokedTokensAreRejected() = withServer { client ->
        assertEquals(HttpStatusCode.Unauthorized, client.get(SyncApi.SURVEYS).status)
        assertEquals(
            HttpStatusCode.Unauthorized,
            client.get(SyncApi.SURVEYS) { header(SyncApi.AUTHORIZATION, "Bearer nope") }.status
        )
        val paired = client.pair()
        store.revokeDevice(paired.deviceId)
        val revoked = client.get(SyncApi.SURVEYS) { header(SyncApi.AUTHORIZATION, "Bearer ${paired.deviceToken}") }
        assertEquals(HttpStatusCode.Unauthorized, revoked.status)
    }

    @Test
    fun pairedDevicesDownloadPublishedSurveys() = withServer { client ->
        val paired = client.pair()
        val response = client.get(SyncApi.SURVEYS) { header(SyncApi.AUTHORIZATION, "Bearer ${paired.deviceToken}") }
        assertEquals(HttpStatusCode.OK, response.status)
        val surveys = response.body<SurveyList>().surveys
        assertEquals(listOf(survey.id), surveys.map { it.id })
        assertEquals(1, surveys.single().version)
    }

    @Test
    fun uploadIsIdempotent() = withServer { client ->
        val paired = client.pair()
        val batch = UploadBatch(listOf(record(paired.deviceId)))
        repeat(2) {
            val response = client.post(SyncApi.RESPONSES) {
                header(SyncApi.AUTHORIZATION, "Bearer ${paired.deviceToken}")
                contentType(ContentType.Application.Json)
                setBody(batch)
            }
            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(batch.records.map { it.id }, response.body<UploadResult>().accepted)
        }
        assertEquals(1L, store.responseCount())
    }

    @Test
    fun oversizedBatchesAreRejected() = withServer { client ->
        val paired = client.pair()
        val one = record(paired.deviceId)
        val batch = UploadBatch(List(SyncApi.MAX_BATCH_SIZE + 1) { one.copy(id = "id-$it") })
        val response = client.post(SyncApi.RESPONSES) {
            header(SyncApi.AUTHORIZATION, "Bearer ${paired.deviceToken}")
            contentType(ContentType.Application.Json)
            setBody(batch)
        }
        assertEquals(HttpStatusCode.BadRequest, response.status)
    }

    @Test
    fun malformedJsonGetsAReadableError() = withServer { client ->
        val response = client.post(SyncApi.PAIR) {
            contentType(ContentType.Application.Json)
            setBody("{not json")
        }
        assertEquals(HttpStatusCode.BadRequest, response.status)
    }

    @Test
    fun selfFillSubmission() = withServer { client ->
        assertEquals(HttpStatusCode.NotFound, client.get(SyncApi.SELF_FILL_SURVEY).status)
        hub.setSelfFillSurvey(survey.id)
        val open = client.get(SyncApi.SELF_FILL_SURVEY)
        assertEquals(HttpStatusCode.OK, open.status)
        val submitted = client.post(SyncApi.SELF_FILL_RESPONSES) {
            contentType(ContentType.Application.Json)
            setBody(SelfFillSubmission(record("browser-1", Source.Self)))
        }
        assertEquals(HttpStatusCode.OK, submitted.status)
        val stored = store.responses(survey.id).first().single()
        assertEquals(Source.Self, stored.source)
        assertEquals(HubService.SELF_FILL_COLLECTOR, stored.collector)
    }

    @Test
    fun selfFillRejectsEnumeratorRecordsAndClosedSurveys() = withServer { client ->
        val closed = client.post(SyncApi.SELF_FILL_RESPONSES) {
            contentType(ContentType.Application.Json)
            setBody(SelfFillSubmission(record("browser", Source.Self)))
        }
        assertEquals(HttpStatusCode.NotFound, closed.status)
        hub.setSelfFillSurvey(survey.id)
        val wrongSource = client.post(SyncApi.SELF_FILL_RESPONSES) {
            contentType(ContentType.Application.Json)
            setBody(SelfFillSubmission(record("browser", Source.Enumerator)))
        }
        assertEquals(HttpStatusCode.BadRequest, wrongSource.status)
    }

    @Test
    fun servesTheWebAppWithWasmMimeType() = withServer { client ->
        val wasm = client.get("/app.wasm")
        assertEquals(HttpStatusCode.OK, wasm.status)
        assertEquals("application/wasm", wasm.headers["Content-Type"])
        val index = client.get("/")
        assertTrue(index.headers["Content-Type"].orEmpty().startsWith("text/html"))
        assertTrue(client.get("/app.js").headers["Content-Type"].orEmpty().contains("javascript"))
        assertEquals(HttpStatusCode.NotFound, client.get("/missing.js").status)
        assertEquals(HttpStatusCode.NotFound, client.get("/../secret").status)
    }

    @Test
    fun pairingLinkOpenedInABrowserExplainsItself() = withServer { client ->
        val page = client.get("/pair?token=abc")
        assertEquals(HttpStatusCode.OK, page.status)
    }

    @Test
    fun detectsVirtualAdapters() {
        assertTrue(LanAddresses.isVirtualName("docker0", ""))
        assertTrue(LanAddresses.isVirtualName("eth3", "VirtualBox Host-Only Ethernet Adapter"))
        assertTrue(!LanAddresses.isVirtualName("en0", "en0"))
        LanAddresses.detect().forEach { assertTrue(it.ip.count { char -> char == '.' } == 3) }
    }
}
