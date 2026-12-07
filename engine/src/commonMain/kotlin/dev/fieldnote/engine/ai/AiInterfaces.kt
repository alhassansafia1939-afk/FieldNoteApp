package dev.fieldnote.engine.ai

import dev.fieldnote.engine.model.QualityRule
import dev.fieldnote.engine.model.Survey

/**
 * A text-in, text-out language model. Implemented on the desktop with Koog (local Ollama or a
 * cloud provider) and by fakes in tests, so the drafting logic itself stays shared and testable.
 */
public interface LanguageModel {
    /** A short name shown in the UI, such as "llama3.2 (local)". */
    public val displayName: String

    /** Sends a [system] instruction and a [prompt] and returns the model's reply. */
    public suspend fun complete(system: String, prompt: String): String
}

/** Turns a plain-language study description into a draft survey. */
public fun interface SurveyDrafter {
    /** Drafts a survey for the study described in [description]. */
    public suspend fun draft(description: String): DraftResult
}

/** Proposes quality rules for an existing survey. */
public fun interface RuleSuggester {
    /** Suggests rules for [survey] that are not already in it. */
    public suspend fun suggest(survey: Survey): SuggestionResult
}

/** The outcome of [SurveyDrafter.draft]. */
public sealed interface DraftResult {
    /**
     * A usable draft. Every question and rule is marked [dev.fieldnote.engine.model.Question.aiGenerated].
     *
     * @property repairs automatic fixes applied to the model's output, shown to the researcher.
     */
    public data class Success(val survey: Survey, val attempts: Int, val repairs: List<String>) : DraftResult

    /** No usable draft could be produced; [message] explains why in plain words. */
    public data class Failure(val message: String) : DraftResult
}

/** The outcome of [RuleSuggester.suggest]. */
public sealed interface SuggestionResult {
    /** Valid suggestions, possibly empty when the model found nothing to add. */
    public data class Success(val rules: List<QualityRule>, val discarded: Int) : SuggestionResult

    /** The model could not be used; [message] explains why. */
    public data class Failure(val message: String) : SuggestionResult
}
