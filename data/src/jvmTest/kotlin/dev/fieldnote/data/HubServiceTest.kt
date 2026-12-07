package dev.fieldnote.data

import dev.fieldnote.data.hub.HubResult
import dev.fieldnote.data.hub.HubService
import dev.fieldnote.data.hub.HubStore
import dev.fieldnote.data.hub.PublishResult
import dev.fieldnote.engine.record.FlagReview
import dev.fieldnote.engine.record.ReviewDecision
import dev.fieldnote.engine.record.Source
import dev.fieldnote.engine.session.Flag
import dev.fieldnote.engine.sync.PairRequest
import dev.fieldnote.engine.sync.SelfFillSubmission
import dev.fieldnote.engine.sync.UploadBatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class HubServiceTest {
    private val clock = TestClock()
    private val store = HubStore(JvmDatabases.inMemoryHub(), Dispatchers.IO, clock)
    private val service = HubService(store, "Test laptop")

    private suspend fun publishSample() {
        store.saveWorkingCopy(TestData.survey)
        assertEquals(PublishResult.Published(1), store.publish(TestData.survey.id))
    }

    private suspend fun pairedDevice(): dev.fieldnote.data.hub.Device {
        val token = store.newPairingToken()
        val response = assertIs<HubResult.Ok<dev.fieldnote.engine.sync.PairResponse>>(
            service.pair(PairRequest(token, "Pixel", "Ama")),
        ).value
        return assertNotNull(service.authenticate("Bearer ${response.deviceToken}"))
    }

    @Test
    fun pairingTokensWorkOnce() = runTest {
        val token = store.newPairingToken()
        assertIs<HubResult.Ok<*>>(service.pair(PairRequest(token, "Pixel", "Ama")))
        val again = assertIs<HubResult.Error>(service.pair(PairRequest(token, "Pixel", "Ama")))
        assertEquals(HubResult.Kind.Unauthorized, again.kind)
    }

    @Test
    fun newTokenInvalidatesTheOldOne() = runTest {
        val old = store.newPairingToken()
        store.newPairingToken()
        assertIs<HubResult.Error>(service.pair(PairRequest(old, "Pixel", "Ama")))
    }

    @Test
    fun pairingTokensExpire() = runTest {
        val token = store.newPairingToken()
        clock.advance(31.minutes)
        assertIs<HubResult.Error>(service.pair(PairRequest(token, "Pixel", "Ama")))
    }

    @Test
    fun pairingNeedsAName() = runTest {
        val result = assertIs<HubResult.Error>(service.pair(PairRequest(store.newPairingToken(), "Pixel", " ")))
        assertEquals(HubResult.Kind.BadRequest, result.kind)
    }

    @Test
    fun revokedAndUnknownTokensAreRejected() = runTest {
        val device = pairedDevice()
        assertNull(service.authenticate(null))
        assertNull(service.authenticate("Bearer nope"))
        store.revokeDevice(device.id)
        assertTrue(store.devices.first().single().revoked)
    }

    @Test
    fun publishingCreatesVersionsAndRejectsInvalidSurveys() = runTest {
        publishSample()
        assertEquals(PublishResult.Published(2), store.publish(TestData.survey.id))
        assertEquals(2, store.publishedSurveys().single().version)
        assertNotNull(store.surveyVersion(TestData.survey.id, 1))
        store.saveWorkingCopy(TestData.survey.copy(id = "bad", title = ""))
        assertIs<PublishResult.Invalid>(store.publish("bad"))
        assertEquals(PublishResult.NotFound, store.publish("missing"))
    }

    @Test
    fun uploadsAreIdempotent() = runTest {
        publishSample()
        val device = pairedDevice()
        val record = TestData.completedRecord(deviceId = device.id)
        val first =
            assertIs<HubResult.Ok<dev.fieldnote.engine.sync.UploadResult>>(
                service.upload(device, UploadBatch(listOf(record)))
            )
        val second =
            assertIs<HubResult.Ok<dev.fieldnote.engine.sync.UploadResult>>(
                service.upload(device, UploadBatch(listOf(record)))
            )
        assertEquals(listOf(record.id), first.value.accepted)
        assertEquals(listOf(record.id), second.value.accepted)
        assertEquals(1L, store.responseCount())
        assertNotNull(store.devices.first().single().lastSyncAt)
    }

    @Test
    fun uploadsRejectForeignAndUnknownRecords() = runTest {
        publishSample()
        val device = pairedDevice()
        val foreign = TestData.completedRecord(deviceId = "someone-else")
        val unknownVersion = TestData.completedRecord(deviceId = device.id).copy(surveyVersion = 9)
        val result = assertIs<HubResult.Ok<dev.fieldnote.engine.sync.UploadResult>>(
            service.upload(device, UploadBatch(listOf(foreign, unknownVersion))),
        ).value
        assertTrue(result.accepted.isEmpty())
        assertEquals(2, result.rejected.size)
    }

    @Test
    fun selfFillOnlyWhenOpenAndRecomputesFlags() = runTest {
        publishSample()
        val published = store.publishedSurveys().single()
        val record = TestData.completedRecord(published, deviceId = "browser", source = Source.Self)
        assertIs<HubResult.Error>(service.submitSelfFill(SelfFillSubmission(record)))

        service.setSelfFillSurvey(published.id)
        assertEquals(published, service.selfFillSurvey())
        val tampered = record.copy(flags = emptyList(), collector = "Someone", durationSeconds = 30)
        assertIs<HubResult.Ok<*>>(service.submitSelfFill(SelfFillSubmission(tampered)))
        val stored = store.responses(published.id).first().single()
        assertEquals(HubService.SELF_FILL_COLLECTOR, stored.collector)
        assertTrue(stored.flags.any { it.ruleId == "age_vs_marriage" && !it.confirmed })
        assertTrue(stored.flags.any { it.ruleId == Flag.TOO_FAST })
    }

    @Test
    fun selfFillRejectsInvalidAnswers() = runTest {
        publishSample()
        val published = store.publishedSurveys().single()
        service.setSelfFillSurvey(published.id)
        val record = TestData.completedRecord(published, deviceId = "browser", source = Source.Self)
        val broken = record.copy(answers = record.answers - "age")
        assertIs<HubResult.Error>(service.submitSelfFill(SelfFillSubmission(broken)))
    }

    @Test
    fun reviewsAreStored() = runTest {
        val review = FlagReview("r", "age_vs_marriage", ReviewDecision.FollowUp, "Call back", clock.now)
        store.saveReview(review)
        store.saveReview(review.copy(decision = ReviewDecision.Accepted))
        assertEquals(ReviewDecision.Accepted, store.reviews.first().single().decision)
    }
}
