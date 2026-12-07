package dev.fieldnote.desktop

import ai.koog.prompt.dsl.prompt
import ai.koog.prompt.executor.model.PromptExecutor
import ai.koog.prompt.llm.LLModel
import dev.fieldnote.engine.ai.LanguageModel
import kotlin.coroutines.cancellation.CancellationException

/**
 * Adapts a Koog [PromptExecutor] to the engine's [LanguageModel], so the drafting logic stays in
 * shared code and Koog is only a desktop detail.
 */
internal class KoogLanguageModel(
    private val executor: PromptExecutor,
    private val model: LLModel,
    override val displayName: String,
) : LanguageModel {
    @Suppress("TooGenericExceptionCaught")
    override suspend fun complete(system: String, prompt: String): String = try {
        val request = prompt("fieldnote") {
            system(system)
            user(prompt)
        }
        executor.execute(request, model).textContent()
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: Exception) {
        // Koog and Ktor report network and API failures with many exception types; the drafter
        // turns this into a readable message. The message never contains the API key.
        error(exception.message?.take(MAX_MESSAGE) ?: exception::class.simpleName.orEmpty())
    }

    private companion object {
        const val MAX_MESSAGE = 200
    }
}
