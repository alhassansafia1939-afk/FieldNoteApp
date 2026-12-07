package dev.fieldnote.engine.ai

import dev.fieldnote.engine.Fixtures
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class LlmRuleSuggesterTest {
    @Test
    fun keepsOnlyValidNewRules() = runTest {
        val reply = """{"rules": [
            {"id": "kids", "condition": "children >= household", "message": "{children} children in {household}"},
            {"id": "dup", "condition": "age < 30 && marital == \"married_20y\"", "message": "Already exists"},
            {"id": "broken", "condition": "age <", "message": "Broken"},
            {"id": "ghost", "condition": "ghost > 1", "message": "Unknown question"}
        ]}"""
        val model = FakeLanguageModel(reply)
        val result = assertIs<SuggestionResult.Success>(LlmRuleSuggester(model).suggest(Fixtures.survey))
        assertEquals(listOf("kids"), result.rules.map { it.id })
        assertTrue(result.rules.single().aiGenerated)
        assertEquals(3, result.discarded)
        assertTrue("marital (SingleChoice): Marital status" in model.prompts.single())
    }

    @Test
    fun reportsUnreadableReplies() = runTest {
        assertIs<SuggestionResult.Failure>(LlmRuleSuggester(FakeLanguageModel("no rules")).suggest(Fixtures.survey))
    }
}
