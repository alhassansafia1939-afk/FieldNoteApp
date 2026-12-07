package dev.fieldnote.engine.ai

import dev.fieldnote.engine.model.Survey
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerializationException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration

/**
 * Suggests quality rules with a [LanguageModel]. Every suggestion is parsed and checked against
 * the survey; invalid ones are discarded rather than shown.
 */
public class LlmRuleSuggester(
    private val model: LanguageModel,
    private val timeout: Duration = LlmSurveyDrafter.DEFAULT_TIMEOUT,
) : RuleSuggester {
    override suspend fun suggest(survey: Survey): SuggestionResult = try {
        withTimeout(timeout) { request(survey) }
    } catch (_: TimeoutCancellationException) {
        SuggestionResult.Failure("${model.displayName} did not answer within ${timeout.inWholeSeconds} s.")
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: IllegalStateException) {
        SuggestionResult.Failure("${model.displayName} could not be reached: ${exception.message.orEmpty()}")
    }

    private suspend fun request(survey: Survey): SuggestionResult {
        val reply = model.complete(Prompts.suggesterSystem, Prompts.suggesterPrompt(survey))
        val json = ModelOutput.extractObject(reply)
            ?: return SuggestionResult.Failure("The AI reply contained no rules.")
        val dto = try {
            ModelOutput.json.decodeFromString(DraftRulesDto.serializer(), json)
        } catch (exception: SerializationException) {
            return SuggestionResult.Failure("The AI reply could not be read: ${exception.message}")
        } catch (exception: IllegalArgumentException) {
            return SuggestionResult.Failure("The AI reply could not be read: ${exception.message}")
        }
        val existing = survey.qualityRules.map { it.condition.replace(" ", "") }.toSet()
        val fresh = dto.rules.filter { it.condition?.replace(" ", "") !in existing }
        val rules = DraftRepair(survey.id).convertRules(fresh, survey)
        return SuggestionResult.Success(rules, discarded = dto.rules.size - rules.size)
    }
}
