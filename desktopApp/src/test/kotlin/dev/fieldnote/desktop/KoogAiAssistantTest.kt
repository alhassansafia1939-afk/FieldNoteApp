package dev.fieldnote.desktop

import dev.fieldnote.data.JvmDatabases
import dev.fieldnote.data.hub.HubStore
import dev.fieldnote.ui.researcher.AiMode
import dev.fieldnote.ui.researcher.AiSettings
import dev.fieldnote.ui.researcher.AiStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/** The AI assistant must always settle on a state, and switching AI off must leave the builder usable. */
class KoogAiAssistantTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = HubStore(JvmDatabases.inMemoryHub(), Dispatchers.IO, Clock.System)
    private val secrets = SecretStore(Files.createTempDirectory("fieldnote-test").resolve("key").toFile())
    private val assistant = KoogAiAssistant(store, secrets, scope)

    @AfterTest
    fun stop() = scope.cancel()

    private fun settled(): AiStatus = runBlocking {
        withTimeout(15.seconds) { assistant.status.first { it !is AiStatus.Detecting } }
    }

    @Test
    fun detectionSettlesWithoutThrowing() {
        assistant.refresh()
        val status = settled()
        assertTrue(status is AiStatus.Ready || status is AiStatus.Unavailable)
        if (status is AiStatus.Unavailable) assertNull(assistant.drafter())
    }

    @Test
    fun turningAiOffDegradesToTemplates() {
        assistant.update(AiSettings(mode = AiMode.Off), apiKey = null)
        runBlocking { withTimeout(15.seconds) { assistant.settings.first { it.mode == AiMode.Off } } }
        val status = assertIs<AiStatus.Unavailable>(settled())
        assertTrue(status.reason.startsWith("AI is turned off"))
        assertNull(assistant.drafter())
        assertNull(assistant.ruleSuggester())
    }
}
