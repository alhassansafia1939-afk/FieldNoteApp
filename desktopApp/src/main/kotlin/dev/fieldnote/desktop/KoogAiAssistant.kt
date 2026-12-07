package dev.fieldnote.desktop

import ai.koog.http.client.ktor.KtorKoogHttpClient
import ai.koog.prompt.executor.clients.anthropic.AnthropicClientSettings
import ai.koog.prompt.executor.clients.anthropic.AnthropicLLMClient
import ai.koog.prompt.executor.clients.anthropic.AnthropicModels
import ai.koog.prompt.executor.clients.openai.OpenAILLMClient
import ai.koog.prompt.executor.clients.openai.OpenAIModels
import ai.koog.prompt.executor.llms.MultiLLMPromptExecutor
import ai.koog.prompt.executor.ollama.client.OllamaClient
import ai.koog.prompt.executor.ollama.client.toLLModel
import ai.koog.prompt.llm.LLModel
import dev.fieldnote.data.hub.HubStore
import dev.fieldnote.engine.Ids
import dev.fieldnote.engine.ai.LanguageModel
import dev.fieldnote.engine.ai.LlmRuleSuggester
import dev.fieldnote.engine.ai.LlmSurveyDrafter
import dev.fieldnote.engine.ai.RuleSuggester
import dev.fieldnote.engine.ai.SurveyDrafter
import dev.fieldnote.ui.researcher.AiAssistant
import dev.fieldnote.ui.researcher.AiMode
import dev.fieldnote.ui.researcher.AiSettings
import dev.fieldnote.ui.researcher.AiStatus
import dev.fieldnote.ui.researcher.CloudProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds

/**
 * Chooses an AI model with graceful degradation: a local Ollama model if one is running, then
 * the researcher's cloud key, then none, in which case the builder still works with templates.
 */
internal class KoogAiAssistant(
    private val store: HubStore,
    private val secrets: SecretStore,
    private val scope: CoroutineScope,
) : AiAssistant {
    private val httpFactory = KtorKoogHttpClient.Factory()
    private val mutableStatus = MutableStateFlow<AiStatus>(AiStatus.Detecting)
    private val mutableSettings = MutableStateFlow(AiSettings())
    private var model: LanguageModel? = null
    private var detection: Job? = null

    override val status: StateFlow<AiStatus> = mutableStatus.asStateFlow()
    override val settings: StateFlow<AiSettings> = mutableSettings.asStateFlow()

    override fun drafter(): SurveyDrafter? =
        model?.let { LlmSurveyDrafter(it, Ids::newId, timeout = settings.value.timeoutSeconds.seconds) }

    override fun ruleSuggester(): RuleSuggester? =
        model?.let { LlmRuleSuggester(it, timeout = settings.value.timeoutSeconds.seconds) }

    override fun refresh() {
        detection?.cancel()
        detection = scope.launch(Dispatchers.IO) {
            mutableStatus.value = AiStatus.Detecting
            val current = loadSettings()
            mutableSettings.value = current
            val chosen = choose(current)
            model = chosen?.first
            mutableStatus.value = chosen?.second ?: AiStatus.Unavailable(reasonWhenNone(current))
        }
    }

    override fun update(settings: AiSettings, apiKey: String?) {
        scope.launch(Dispatchers.IO) {
            store.writeSetting(MODE, settings.mode.name)
            store.writeSetting(PROVIDER, settings.provider.name)
            store.writeSetting(TIMEOUT, settings.timeoutSeconds.toString())
            when {
                apiKey == null -> Unit
                apiKey.isEmpty() -> CloudProvider.entries.forEach { secrets.delete(it.name) }
                else -> secrets.write(settings.provider.name, apiKey)
            }
            refresh()
        }
    }

    private suspend fun loadSettings(): AiSettings {
        val provider = store.readSetting(PROVIDER)?.let { saved -> CloudProvider.entries.firstOrNull { it.name == saved } }
            ?: CloudProvider.Anthropic
        return AiSettings(
            mode = store.readSetting(MODE)?.let { saved -> AiMode.entries.firstOrNull { it.name == saved } } ?: AiMode.Auto,
            provider = provider,
            hasCloudKey = cloudKey(provider) != null,
            timeoutSeconds = store.readSetting(TIMEOUT)?.toIntOrNull() ?: AiSettings.DEFAULT_TIMEOUT_SECONDS,
        )
    }

    private suspend fun choose(settings: AiSettings): Pair<LanguageModel, AiStatus>? {
        val useLocal = settings.mode == AiMode.Auto || settings.mode == AiMode.LocalOnly
        val useCloud = settings.mode == AiMode.Auto || settings.mode == AiMode.CloudOnly
        if (useLocal) localModel()?.let { return it }
        if (useCloud) cloudModel(settings.provider)?.let { return it }
        return null
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun localModel(): Pair<LanguageModel, AiStatus>? {
        val client = OllamaClient(httpFactory, OllamaClient.DEFAULT_BASE_URL)
        val cards = try {
            withTimeoutOrNull(OLLAMA_PROBE_SECONDS.seconds) { client.getModels() }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            // Ollama is not running: that is normal, and the next option is tried.
            null
        } ?: return null
        val card = cards.filterNot { it.name.contains("embed", ignoreCase = true) }
            .sortedBy { card ->
                preferredLocalModels.indexOfFirst {
                    card.name.startsWith(it)
                }.let { if (it < 0) Int.MAX_VALUE else it }
            }
            .firstOrNull() ?: return null
        val language = KoogLanguageModel(MultiLLMPromptExecutor(client), card.toLLModel(), "${card.name} (Ollama)")
        return language to AiStatus.Ready("${card.name} on this laptop (Ollama). Nothing leaves this laptop.", isLocal = true)
    }

    private fun cloudModel(provider: CloudProvider): Pair<LanguageModel, AiStatus>? {
        val key = cloudKey(provider) ?: return null
        val (client, llModel) = when (provider) {
            CloudProvider.Anthropic -> AnthropicLLMClient(
                apiKey = key,
                settings = AnthropicClientSettings(modelVersionsMap = mapOf(claudeModel to claudeModel.id)),
                httpClientFactory = httpFactory,
            ) to claudeModel
            CloudProvider.OpenAi -> OpenAILLMClient(apiKey = key, httpClientFactory = httpFactory) to OpenAIModels.Chat.GPT5Mini
        }
        val language = KoogLanguageModel(
            MultiLLMPromptExecutor(client),
            llModel,
            "${provider.displayName} ${llModel.id}"
        )
        return language to AiStatus.Ready("${llModel.id} via ${provider.displayName}, with your API key", isLocal = false)
    }

    private fun cloudKey(provider: CloudProvider): String? {
        val variable = if (provider == CloudProvider.Anthropic) "ANTHROPIC_API_KEY" else "OPENAI_API_KEY"
        return System.getenv(variable)?.takeIf { it.isNotBlank() } ?: secrets.read(provider.name)
    }

    private fun reasonWhenNone(settings: AiSettings): String = when (settings.mode) {
        AiMode.Off -> "AI is turned off in Settings. Templates and manual editing work as usual."
        AiMode.LocalOnly -> "No local model found. Install Ollama and run “ollama pull llama3.2”, then Detect again."
        AiMode.CloudOnly -> "Add an API key for ${settings.provider.displayName} in Settings."
        AiMode.Auto -> "No local model and no cloud key. Install Ollama (“ollama pull llama3.2”) or add a cloud API key in Settings."
    }

    private companion object {
        const val MODE = "ai_mode"
        const val PROVIDER = "ai_provider"
        const val TIMEOUT = "ai_timeout_seconds"
        const val OLLAMA_PROBE_SECONDS = 3

        val preferredLocalModels = listOf("llama3", "qwen", "mistral", "gemma", "phi")

        /** The latest Claude Sonnet, with the capabilities Koog declares for its Sonnet family. */
        val claudeModel: LLModel = AnthropicModels.Sonnet_5.copy(id = "claude-sonnet-5-5")
    }
}
