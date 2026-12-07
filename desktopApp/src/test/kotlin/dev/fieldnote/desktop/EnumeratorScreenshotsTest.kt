package dev.fieldnote.desktop

import dev.fieldnote.data.JvmDatabases
import dev.fieldnote.data.enumerator.EnumeratorStore
import dev.fieldnote.data.enumerator.Pairing
import dev.fieldnote.data.sync.HubClient
import dev.fieldnote.data.sync.Syncer
import dev.fieldnote.engine.record.ResponseRecord
import dev.fieldnote.engine.record.Source
import dev.fieldnote.engine.session.Outcome
import dev.fieldnote.engine.templates.SurveyTemplates
import dev.fieldnote.ui.enumerator.EnumeratorApp
import dev.fieldnote.ui.enumerator.EnumeratorDependencies
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

class EnumeratorScreenshotsTest {
    private val store = EnumeratorStore(JvmDatabases.inMemoryEnumerator(), Dispatchers.IO)
    private val dependencies = EnumeratorDependencies(
        store = store,
        syncer = Syncer(store, HubClient(HubClient.createHttpClient()), Clock.System),
        clock = Clock.System,
        deviceName = "Test phone",
        qrScanner = null,
    )

    private fun phone(name: String) =
        ScreenshotRenderer.render(name, width = 400, height = 820) { EnumeratorApp(dependencies) }

    @Test
    fun pairScreen() {
        assertTrue(phone("phone-pair").length() > 0)
    }

    @Test
    fun homeScreen() {
        runBlocking {
            val now = Clock.System.now()
            store.savePairing(
                Pairing(
                    "http://192.168.1.20:8080",
                    "d1",
                    "t",
                    "Ama",
                    "Fieldnote on lab-laptop",
                    now - 30.hours,
                    now - 3.hours
                )
            )
            val survey = SurveyTemplates.sample()
            store.saveSurveys(listOf(survey), now)
            listOf("H-014" to 1, "H-015" to 0).forEachIndexed { index, (label, flags) ->
                val record = ResponseRecord(
                    id = "r$index", responseId = "r$index", surveyId = survey.id, surveyVersion = 1, deviceId = "d1",
                    collector = "Ama", source = Source.Enumerator, outcome = Outcome.Completed,
                    startedAt = now - (2 + index).hours, completedAt = now - (1 + index).hours, durationSeconds = 600,
                    answers = emptyMap(),
                    flags = List(
                        flags
                    ) {
                        dev.fieldnote.engine.record.RecordedFlag(
                            "age_vs_marriage",
                            dev.fieldnote.engine.model.Severity.Error,
                            "m"
                        )
                    },
                )
                store.finish("none", record, label)
            }
        }
        phone("phone-home")
    }
}
