package dev.fieldnote.ui.researcher

import dev.fieldnote.data.hub.HubService
import dev.fieldnote.data.hub.HubStore
import dev.fieldnote.engine.Ids
import dev.fieldnote.engine.ai.RuleSuggester
import dev.fieldnote.engine.ai.SurveyDrafter
import dev.fieldnote.engine.export.CsvExport
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Clock

/** The state of the laptop's embedded server. */
public sealed interface ServerStatus {
    /** Starting up. */
    public data object Starting : ServerStatus

    /**
     * Listening on [port]; phones reach it at [address].
     *
     * @property addresses every LAN address found, for the picker in Settings.
     */
    public data class Running(val address: String?, val addresses: List<String>, val port: Int) : ServerStatus {
        /** The base URL phones use, or `null` when the laptop has no LAN address. */
        val baseUrl: String? get() = address?.let { "http://$it:$port" }
    }

    /** Could not start. */
    public data class Failed(val message: String) : ServerStatus
}

/** The outcome of an export. */
public sealed interface ExportResult {
    /** Files written to [folder]. */
    public data class Saved(val folder: String, val files: List<String>) : ExportResult

    /** Writing failed. */
    public data class Failed(val message: String) : ExportResult
}

/** Platform services of the laptop: the server, files and folders. Implemented by the desktop app. */
public interface HubHost {
    /** The server state. */
    public val server: StateFlow<ServerStatus>

    /** Chooses which LAN address appears in QR codes. */
    public fun chooseAddress(address: String)

    /** Writes the CSV files of an export into a new folder named after [name]. */
    public suspend fun export(name: String, export: CsvExport): ExportResult

    /** Opens a folder in the system file browser. */
    public fun openFolder(path: String)
}

/** Which AI the builder can use right now. */
public sealed interface AiStatus {
    /** Looking for a local model. */
    public data object Detecting : AiStatus

    /** A model is ready; [description] says which, such as "llama3.2 on this laptop (Ollama)". */
    public data class Ready(val description: String, val isLocal: Boolean) : AiStatus

    /** No AI available; [reason] says why and what to do. The builder works fully without it. */
    public data class Unavailable(val reason: String) : AiStatus
}

/** The cloud providers a researcher can bring an API key for. */
public enum class CloudProvider(public val displayName: String) {
    Anthropic("Anthropic (Claude)"),
    OpenAi("OpenAI"),
}

/** How the researcher wants AI to be used. */
public enum class AiMode(public val displayName: String) {
    Auto("Automatic: local model first, then cloud"),
    LocalOnly("Local model only (Ollama)"),
    CloudOnly("Cloud only, with my API key"),
    Off("Off: never use AI"),
}

/** AI settings, without the key itself, which never leaves the secret store. */
public data class AiSettings(
    val mode: AiMode = AiMode.Auto,
    val provider: CloudProvider = CloudProvider.Anthropic,
    val hasCloudKey: Boolean = false,
    val timeoutSeconds: Int = DEFAULT_TIMEOUT_SECONDS,
) {
    public companion object {
        /** About 20 seconds, as the default limit for one AI request. */
        public const val DEFAULT_TIMEOUT_SECONDS: Int = 20
    }
}

/** AI drafting and rule suggestions with graceful degradation. Implemented on the desktop with Koog. */
public interface AiAssistant {
    /** Which AI is available. */
    public val status: StateFlow<AiStatus>

    /** The current settings. */
    public val settings: StateFlow<AiSettings>

    /** A drafter, or `null` when no AI is available. */
    public fun drafter(): SurveyDrafter?

    /** A rule suggester, or `null` when no AI is available. */
    public fun ruleSuggester(): RuleSuggester?

    /** Looks for available models again. */
    public fun refresh()

    /** Saves settings; a non-null [apiKey] replaces the stored key, an empty one deletes it. */
    public fun update(settings: AiSettings, apiKey: String?)
}

/** Everything the researcher app needs, passed down by constructor injection. */
public class ResearcherDependencies(
    public val store: HubStore,
    public val service: HubService,
    public val host: HubHost,
    public val ai: AiAssistant,
    public val clock: Clock,
    public val newId: () -> String = Ids::newId,
)
