package dev.fieldnote.engine.ai

import dev.fieldnote.engine.design.SurveyValidator
import dev.fieldnote.engine.model.QuestionType
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class LlmSurveyDrafterTest {
    private fun drafter(model: LanguageModel) = LlmSurveyDrafter(model, newId = { "draft-1" })

    @Test
    fun acceptsValidOutputOnFirstAttempt() = runTest {
        val result = assertIs<DraftResult.Success>(drafter(FakeLanguageModel(DraftReplies.valid)).draft("water study"))
        assertEquals(1, result.attempts)
        assertEquals("draft-1", result.survey.id)
        assertEquals("Water access study", result.survey.title)
        assertEquals(5, result.survey.questions.size)
        assertEquals(1, result.survey.qualityRules.size)
        assertTrue(result.repairs.isEmpty(), result.repairs.toString())
        assertTrue(SurveyValidator.isPublishable(result.survey))
    }

    @Test
    fun marksEverythingAsAiGenerated() = runTest {
        val survey = assertIs<DraftResult.Success>(drafter(FakeLanguageModel(DraftReplies.valid)).draft("x")).survey
        assertTrue(survey.questions.all { it.aiGenerated })
        assertTrue(survey.qualityRules.all { it.aiGenerated })
    }

    @Test
    fun extractsJsonFromProseAndCodeFences() = runTest {
        assertIs<DraftResult.Success>(drafter(FakeLanguageModel(DraftReplies.fencedWithProse)).draft("x"))
    }

    @Test
    fun repairsFixableProblems() = runTest {
        val result = assertIs<DraftResult.Success>(drafter(FakeLanguageModel(DraftReplies.repairable)).draft("clinic"))
        val survey = result.survey
        assertEquals(QuestionType.Consent, survey.questions.first().type)
        val reason = survey.question("visit_reason")
        assertEquals(QuestionType.SingleChoice, reason?.type)
        assertEquals(listOf("sick", "checkup"), reason?.choices?.map { it.code })
        assertEquals(QuestionType.ShortText, survey.question("wait")?.type)
        assertEquals(null, survey.question("satisfied")?.relevantIf)
        assertTrue(survey.qualityRules.isEmpty())
        assertTrue(result.repairs.any { it.startsWith("Added a consent question") })
        assertTrue(result.repairs.any { it.startsWith("Renamed question id 'Visit Reason'") })
        assertTrue(result.repairs.any { it.startsWith("Removed the duplicate choice 'sick'") })
        assertTrue(result.repairs.any { "unknown type 'slider'" in it })
        assertTrue(result.repairs.any { it.startsWith("Removed the show-if of 'satisfied'") })
        assertTrue(result.repairs.any { it.startsWith("Dropped rule \"nonexistent > 3\"") })
        assertTrue(SurveyValidator.isPublishable(survey))
    }

    @Test
    fun regeneratesWithFeedbackAfterInvalidOutput() = runTest {
        val model = FakeLanguageModel("I cannot do JSON today", DraftReplies.empty, DraftReplies.valid)
        val result = assertIs<DraftResult.Success>(drafter(model).draft("water"))
        assertEquals(3, result.attempts)
        assertTrue("could not be used" in model.prompts[1])
        assertTrue("The reply contained no JSON object" in model.prompts[1])
        assertTrue("The survey has no questions besides consent" in model.prompts[2])
    }

    @Test
    fun failsAfterTheLastAttempt() = runTest {
        val model = FakeLanguageModel("{not json")
        val result = assertIs<DraftResult.Failure>(drafter(model).draft("water"))
        assertEquals(LlmSurveyDrafter.DEFAULT_ATTEMPTS, model.prompts.size)
        assertTrue(result.message.startsWith("The AI draft was still invalid after 3 attempts"))
    }

    @Test
    fun timesOut() = runTest {
        val drafter = LlmSurveyDrafter(FakeLanguageModel("", hang = true), { "id" }, timeout = 20.seconds)
        val result = assertIs<DraftResult.Failure>(drafter.draft("water"))
        assertTrue(result.message.startsWith("Fake model did not answer within 20 s"))
    }

    @Test
    fun reportsUnreachableModels() = runTest {
        val broken = object : LanguageModel {
            override val displayName = "Ollama"
            override suspend fun complete(system: String, prompt: String): String = error("connection refused")
        }
        val result = assertIs<DraftResult.Failure>(drafter(broken).draft("water"))
        assertEquals("Ollama could not be reached: connection refused", result.message)
    }

    @Test
    fun rejectsEmptyDescriptions() = runTest {
        assertIs<DraftResult.Failure>(drafter(FakeLanguageModel(DraftReplies.valid)).draft("  "))
    }

    @Test
    fun sanitizesIds() {
        assertEquals("how_old_are_you", DraftRepair.sanitizeId("How old are you?", "q"))
        assertEquals("q_1st_visit", DraftRepair.sanitizeId("1st visit", "q"))
        assertEquals("q", DraftRepair.sanitizeId("???", "q"))
    }
}
