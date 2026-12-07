package dev.fieldnote.data

import dev.fieldnote.data.enumerator.Draft
import dev.fieldnote.data.enumerator.EnumeratorStore
import dev.fieldnote.data.enumerator.Pairing
import dev.fieldnote.engine.session.SessionMode
import dev.fieldnote.engine.session.SurveySession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EnumeratorStoreTest {
    private val clock = TestClock()
    private val store = EnumeratorStore(JvmDatabases.inMemoryEnumerator(), Dispatchers.IO)

    @Test
    fun storesAndClearsPairing() = runTest {
        assertNull(store.pairing.first())
        val pairing = Pairing("http://10.0.0.2:8080", "dev", "tok", "Ama", "Lab laptop", clock.now, null)
        store.savePairing(pairing)
        assertEquals(pairing, store.pairing.first())
        store.recordSync(clock.now)
        assertEquals(clock.now, store.currentPairing()?.lastSyncAt)
        store.unpair()
        assertNull(store.currentPairing())
    }

    @Test
    fun keepsLatestSurveyVersionAndOlderOnes() = runTest {
        store.saveSurveys(listOf(TestData.survey), clock.now)
        store.saveSurveys(listOf(TestData.survey.copy(version = 2, title = "V2")), clock.now)
        assertEquals(listOf(2), store.surveys.first().map { it.version })
        assertEquals(TestData.survey, store.survey(TestData.survey.id, 1))
    }

    @Test
    fun draftsRoundTripAndFinishingRemovesThem() = runTest {
        val session = SurveySession.start(TestData.survey, SessionMode.Enumerator, clock.now)
        val draft = Draft("d1", TestData.survey.id, 1, null, "H-1", session.snapshot(clock.now), clock.now)
        store.saveDraft(draft)
        assertEquals(draft, store.draft("d1"))
        assertEquals(1, store.drafts.first().size)

        val record = TestData.completedRecord(deviceId = "dev")
        store.finish("d1", record, "H-1")
        assertTrue(store.drafts.first().isEmpty())
        assertEquals(record, store.record(record.id))
        assertEquals(1L, store.pendingCount.first())
    }

    @Test
    fun recordsAreAppendOnly() = runTest {
        val record = TestData.completedRecord(deviceId = "dev")
        store.finish("none", record, "H-1")
        assertFailsWith<Exception> { store.finish("none", record.copy(collector = "Changed"), "H-1") }
        assertEquals("Ama", store.record(record.id)?.collector)
    }

    @Test
    fun listsLatestRevisionOnly() = runTest {
        val original = TestData.completedRecord(deviceId = "dev")
        val edit = original.copy(
            id = "edit",
            revision = 2,
            completedAt = original.completedAt + kotlin.time.Duration.parse("1m")
        )
        store.finish("a", original, "H-1")
        store.finish("b", edit, "H-1")
        val summaries = store.interviews.first()
        assertEquals(listOf("edit"), summaries.map { it.id })
        assertEquals(2, summaries.single().revision)
        assertEquals(1, summaries.single().flagCount)
    }

    @Test
    fun marksSyncedAndCountsPending() = runTest {
        val first = TestData.completedRecord(deviceId = "dev", respondentId = "H-1")
        val second = TestData.completedRecord(deviceId = "dev", respondentId = "H-2")
        store.finish("a", first, "H-1")
        store.finish("b", second, "H-2")
        assertEquals(2, store.unsynced(50).size)
        store.markSynced(listOf(first.id), clock.now)
        assertEquals(listOf(second.id), store.unsynced(50).map { it.id })
        assertEquals(1L, store.pendingCount.first())
    }

    @Test
    fun knownRespondentIdsExcludeTheEditedInterview() = runTest {
        val first = TestData.completedRecord(deviceId = "dev", respondentId = "H-1")
        store.finish("a", first, "H-1")
        store.finish("b", TestData.completedRecord(deviceId = "dev", respondentId = "H-2"), "H-2")
        assertEquals(setOf("H-1", "H-2"), store.knownRespondentIds(TestData.survey.id, null))
        assertEquals(setOf("H-2"), store.knownRespondentIds(TestData.survey.id, first.responseId))
    }
}
