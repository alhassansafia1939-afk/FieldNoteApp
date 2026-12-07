package dev.fieldnote.desktop

import dev.fieldnote.data.JvmDatabases
import dev.fieldnote.data.enumerator.EnumeratorStore
import dev.fieldnote.data.hub.DashboardStats
import dev.fieldnote.data.hub.HubService
import dev.fieldnote.data.hub.HubStore
import dev.fieldnote.data.sync.ApiResult
import dev.fieldnote.data.sync.HubClient
import dev.fieldnote.data.sync.SyncProgress
import dev.fieldnote.data.sync.Syncer
import dev.fieldnote.engine.Ids
import dev.fieldnote.engine.export.Csv
import dev.fieldnote.engine.export.CsvExporter
import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.record.RecordOrigin
import dev.fieldnote.engine.record.ResponseRecords
import dev.fieldnote.engine.record.Source
import dev.fieldnote.engine.session.SessionMode
import dev.fieldnote.engine.session.SurveySession
import dev.fieldnote.engine.sync.PairingLink
import dev.fieldnote.engine.sync.SelfFillSubmission
import dev.fieldnote.engine.templates.SurveyTemplates
import dev.fieldnote.server.HubServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/**
 * The definition of done over a real network socket: the laptop publishes a survey and runs its
 * server; a phone pairs, interviews twice offline (one confirmed contradiction) and syncs; a
 * respondent submits through the self-fill endpoint; the dashboard and the CSV export see all three.
 */
class EndToEndTest {
    private val hubStore = HubStore(JvmDatabases.inMemoryHub(), Dispatchers.IO, Clock.System)
    private val hub = HubService(hubStore, "Test laptop")
    private val server = HubServer(hub)
    private val client = HubClient(HubClient.createHttpClient())

    @AfterTest
    fun stop() = server.stop()

    private fun interview(survey: Survey, mode: SessionMode, age: Long, marital: String, id: String): SurveySession {
        var now = Clock.System.now()
        var session = SurveySession.start(survey, mode, now)
        listOf(
            "consent" to Answer.Selected("yes"), "respondent_id" to Answer.Text(id), "age" to Answer.Whole(age),
            "gender" to Answer.Selected("female"), "marital_status" to Answer.Selected(marital),
            "household_size" to Answer.Whole(4), "children_under_5" to Answer.Whole(1),
            "water_source" to Answer.Selected("borehole"), "owns_phone" to Answer.Selected("yes"),
            "phone_types" to Answer.MultiSelected(listOf("basic", "smartphone")),
            "sat_water" to Answer.Selected("2"), "sat_health" to Answer.Selected("4"),
            "sat_school" to Answer.Selected("3"), "sat_roads" to Answer.Selected("1"),
            "comments" to Answer.Text("Road floods, \"often\", in the rains"),
        ).forEach { (question, answer) -> session = session.answer(question, answer) }
        if (mode == SessionMode.Enumerator && session.flags.isNotEmpty()) {
            session = session.confirm("age_vs_marriage", "Saw the marriage certificate")
        }
        repeat(survey.questions.size + 1) {
            now += 20.seconds
            session = session.next(now)
        }
        return session.complete(now + 5.seconds)
    }

    @Test
    fun fieldworkRoundTrip() = runBlocking {
        hubStore.saveWorkingCopy(SurveyTemplates.sample())
        hubStore.publish(SurveyTemplates.sample().id)
        val port = server.start(preferredPort = 18080)
        val baseUrl = "http://127.0.0.1:$port"

        // The phone pairs with the one-time code from the QR link and downloads the survey.
        val phone = EnumeratorStore(JvmDatabases.inMemoryEnumerator(), Dispatchers.IO)
        val syncer = Syncer(phone, client, Clock.System)
        val link = assertIs<PairingLink>(PairingLink.parse(PairingLink(baseUrl, hubStore.newPairingToken()).toString()))
        val pairing = assertIs<ApiResult.Success<dev.fieldnote.data.enumerator.Pairing>>(
            syncer.pair(link, "Ama", "Pixel 7")
        ).value
        val survey = phone.surveys.first().single()

        // Two interviews offline: one with a confirmed contradiction.
        listOf(
            interview(survey, SessionMode.Enumerator, 15, "married_20y", "H-1"),
            interview(survey, SessionMode.Enumerator, 41, "married_5_19", "H-2")
        )
            .forEachIndexed { index, session ->
                val origin = RecordOrigin(pairing.deviceId, pairing.enumeratorName, Source.Enumerator)
                val record = requireNotNull(
                    ResponseRecords.fromSession(session, Ids.newId(), origin, Clock.System.now())
                )
                phone.finish("draft-$index", record, "H-${index + 1}")
            }

        // Back on the laptop's Wi-Fi: sync.
        val done = assertIs<SyncProgress.Done>(syncer.sync().toList().last())
        assertEquals(2, done.uploaded)
        assertEquals(0L, phone.pendingCount.first())

        // A respondent fills in the survey in a browser.
        hub.setSelfFillSurvey(survey.id)
        val selfSurvey = assertIs<ApiResult.Success<Survey?>>(client.selfFillSurvey(baseUrl)).value
        val selfSession = interview(requireNotNull(selfSurvey), SessionMode.SelfFill, 33, "never_married", "S-1")
        val selfRecord = requireNotNull(
            ResponseRecords.fromSession(
                selfSession,
                Ids.newId(),
                RecordOrigin("browser", "Self-fill", Source.Self),
                Clock.System.now()
            )
        )
        assertIs<ApiResult.Success<*>>(client.submitSelfFill(baseUrl, SelfFillSubmission(selfRecord)))

        // The dashboard shows all three responses and the confirmed flag.
        val records = hubStore.responses(survey.id).first()
        val stats = DashboardStats.compute(survey, records, emptyList())
        assertEquals(3, stats.completed)
        assertEquals(1, stats.selfFilled)
        val flag = stats.flags.single { it.flag.ruleId == "age_vs_marriage" }
        assertTrue(flag.flag.confirmed)
        assertEquals("Saw the marriage certificate", flag.flag.note)

        // The CSV export has one row per response, 0/1 columns and escaped text.
        val export = CsvExporter.export(survey, records)
        val rows = export.data.removePrefix(Csv.BYTE_ORDER_MARK).trimEnd().split("\r\n")
        assertEquals(4, rows.size)
        assertTrue(rows[0].contains("phone_types_basic,phone_types_smartphone,phone_types_tablet"))
        assertTrue(rows.drop(1).all { it.contains(",1,1,0,") })
        assertTrue(rows[1].contains("\"Road floods, \"\"often\"\", in the rains\""))
    }
}
