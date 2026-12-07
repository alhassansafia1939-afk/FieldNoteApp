package dev.fieldnote.engine.ai

import dev.fieldnote.engine.design.SurveyValidator
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Survey
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerializationException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Drafts surveys with a [LanguageModel]: ask for JSON, repair what is safely repairable, validate
 * with the engine, and ask again with the list of problems when the result is still unusable.
 *
 * @param newId creates the id of the drafted survey.
 * @param maxAttempts how many times to ask the model before giving up.
 * @param timeout the time limit for the whole draft, so the UI never waits forever.
 */
public class LlmSurveyDrafter(
    private val model: LanguageModel,
    private val newId: () -> String,
    private val maxAttempts: Int = DEFAULT_ATTEMPTS,
    private val timeout: Duration = DEFAULT_TIMEOUT,
) : SurveyDrafter {
    override suspend fun draft(description: String): DraftResult {
        if (description.isBlank()) return DraftResult.Failure("Describe the study first.")
        return try {
            withTimeout(timeout) { attempt(description) }
        } catch (_: TimeoutCancellationException) {
            DraftResult.Failure(
                "${model.displayName} did not answer within ${timeout.inWholeSeconds} s. " +
                    "Try again, use a smaller model, or start from a template.",
            )
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: IllegalStateException) {
            DraftResult.Failure("${model.displayName} could not be reached: ${exception.message.orEmpty()}")
        }
    }

    private suspend fun attempt(description: String): DraftResult {
        var problems = emptyList<String>()
        for (attempt in 1..maxAttempts) {
            val prompt = if (problems.isEmpty()) {
                Prompts.drafterPrompt(description)
            } else {
                Prompts.retryPrompt(description, problems)
            }
            val reply = model.complete(Prompts.drafterSystem, prompt)
            when (val outcome = interpret(reply)) {
                is Attempt.Usable -> return DraftResult.Success(outcome.survey, attempt, outcome.repairs)
                is Attempt.Unusable -> problems = outcome.problems
            }
        }
        return DraftResult.Failure(
            "The AI draft was still invalid after $maxAttempts attempts (${problems.firstOrNull().orEmpty()}). " +
                "Start from a template instead, or rephrase the description.",
        )
    }

    private fun interpret(reply: String): Attempt {
        val json = ModelOutput.extractObject(reply) ?: return Attempt.Unusable(listOf("The reply contained no JSON object"))
        val dto = try {
            ModelOutput.json.decodeFromString(DraftSurveyDto.serializer(), json)
        } catch (exception: SerializationException) {
            return Attempt.Unusable(listOf("The JSON did not match the requested shape: ${exception.message}"))
        } catch (exception: IllegalArgumentException) {
            return Attempt.Unusable(listOf("The JSON could not be read: ${exception.message}"))
        }
        val (survey, repairs) = DraftRepair(newId()).repair(dto)
        val errors = SurveyValidator.validate(survey).filter { it.isError }.map { "${it.location}: ${it.message}" } +
            listOfNotNull(NO_QUESTIONS.takeIf { survey.questions.none { it.type != QuestionType.Consent } })
        return if (errors.isEmpty()) {
            Attempt.Usable(survey, repairs)
        } else {
            Attempt.Unusable(errors)
        }
    }

    private sealed interface Attempt {
        data class Usable(val survey: Survey, val repairs: List<String>) : Attempt

        data class Unusable(val problems: List<String>) : Attempt
    }

    public companion object {
        private const val NO_QUESTIONS = "The survey has no questions besides consent"

        /** Ask at most three times: the first answer and two corrections. */
        public const val DEFAULT_ATTEMPTS: Int = 3

        /** About 20 seconds, so the builder never feels stuck. */
        public val DEFAULT_TIMEOUT: Duration = 20.seconds
    }
}
