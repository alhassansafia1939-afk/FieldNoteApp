package dev.fieldnote.desktop

import dev.fieldnote.engine.ai.RuleSuggester
import dev.fieldnote.engine.ai.SurveyDrafter
import dev.fieldnote.engine.export.CsvExport
import dev.fieldnote.ui.researcher.AiAssistant
import dev.fieldnote.ui.researcher.AiSettings
import dev.fieldnote.ui.researcher.AiStatus
import dev.fieldnote.ui.researcher.ExportResult
import dev.fieldnote.ui.researcher.HubHost
import dev.fieldnote.ui.researcher.ServerStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A host with a fixed address, for screenshots. */
class FakeHost : HubHost {
    override val server: StateFlow<ServerStatus> =
        MutableStateFlow(ServerStatus.Running("192.168.1.20", listOf("192.168.1.20"), 8080))

    override fun chooseAddress(address: String) = Unit

    override suspend fun export(name: String, export: CsvExport): ExportResult = ExportResult.Saved("/tmp", emptyList())

    override fun openFolder(path: String) = Unit
}

/** An AI assistant reporting a local model, for screenshots. */
class FakeAi : AiAssistant {
    override val status: StateFlow<AiStatus> = MutableStateFlow(
        AiStatus.Ready("llama3.2 on this laptop (Ollama)", isLocal = true)
    )
    override val settings: StateFlow<AiSettings> = MutableStateFlow(AiSettings())

    override fun drafter(): SurveyDrafter? = null

    override fun ruleSuggester(): RuleSuggester? = null

    override fun refresh() = Unit

    override fun update(settings: AiSettings, apiKey: String?) = Unit
}
