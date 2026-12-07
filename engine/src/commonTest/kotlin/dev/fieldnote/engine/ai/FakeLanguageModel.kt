package dev.fieldnote.engine.ai

import kotlinx.coroutines.awaitCancellation

/** Replies with scripted answers in order and records the prompts it received. */
class FakeLanguageModel(private vararg val replies: String, private val hang: Boolean = false) : LanguageModel {
    val prompts = mutableListOf<String>()

    override val displayName: String = "Fake model"

    override suspend fun complete(system: String, prompt: String): String {
        prompts += prompt
        if (hang) awaitCancellation()
        return replies.getOrElse(prompts.size - 1) { replies.last() }
    }
}

object DraftReplies {
    val valid = """
        {"title": "Water access study", "description": "Household water access",
         "sections": [
          {"title": "Consent", "questions": [{"id": "consent", "type": "consent", "label": "Consent", "hint": "Do you agree?"}]},
          {"title": "Household", "questions": [
            {"id": "age", "type": "integer", "label": "Age of respondent", "min": 15, "max": 110},
            {"id": "marital", "type": "single_choice", "label": "Marital status",
             "choices": [{"code": "never", "label": "Never married"}, {"code": "married_20y", "label": "Married 20+ years"}]},
            {"id": "has_tap", "type": "yes_no", "label": "Do you have a tap at home?"},
            {"id": "tap_hours", "type": "integer", "label": "Hours of water per day", "relevantIf": "has_tap == \"yes\"",
             "constraint": ". <= 24", "constraintMessage": "At most 24"}
          ]}
         ],
         "qualityRules": [{"id": "young_married", "condition": "age < 30 && marital == \"married_20y\"",
           "message": "Age {age} but married 20+ years", "severity": "error"}]}
    """.trimIndent()

    val fencedWithProse = "Sure! Here is your survey:\n```json\n$valid\n```\nLet me know if you need changes."

    /** Repairable: no consent, odd ids, duplicate choices, an unknown type and a broken expression. */
    val repairable = """
        {"title": "Clinic survey", "sections": [{"title": "Visit", "questions": [
          {"id": "Visit Reason", "type": "select_one", "label": "Why did you come?",
           "choices": [{"code": "sick", "label": "Sick"}, {"code": "sick", "label": "Sick again"}, {"code": "checkup", "label": "Checkup"}]},
          {"id": "wait", "type": "slider", "label": "How long did you wait?"},
          {"id": "satisfied", "type": "yes_no", "label": "Satisfied?", "relevantIf": "unknown_question == \"x\""}
        ]}],
        "qualityRules": [{"id": "bad", "condition": "nonexistent > 3", "message": "Broken"}]}
    """.trimIndent()

    /** Unrepairable: a choice question whose min > max is fine, but an empty survey is not. */
    const val empty = """{"title": "Nothing", "sections": []}"""
}
