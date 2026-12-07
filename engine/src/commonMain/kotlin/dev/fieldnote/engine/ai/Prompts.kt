package dev.fieldnote.engine.ai

import dev.fieldnote.engine.model.Survey

/** The instructions sent to language models. Kept in one place so they are easy to review. */
internal object Prompts {
    private const val EXPRESSIONS = """
Expressions (used in relevantIf, constraint and quality rule conditions):
- Refer to other questions by their id, for example: age >= 18
- Compare with == != < <= > >=, combine with && || ! and parentheses.
- Text and choice codes use double quotes: owns_phone == "yes"
- Lists: marital_status in ["married_lt5", "married_20y"]
- Functions: count_selected(q), is_answered(q), selected(q, "code")
- In a constraint, a single dot (.) means this question's own answer, for example: . <= household_size
- Yes/no and consent questions have the choice codes "yes" and "no".
- Only refer to question ids that exist in the survey."""

    val drafterSystem: String = """
You design survey questionnaires for student researchers doing offline field data collection.
Reply with ONE JSON object and nothing else. Use this exact shape:
{
  "title": "string",
  "description": "string",
  "sections": [
    {"title": "string", "questions": [
      {"id": "snake_case_variable_name", "type": "single_choice|multiple_choice|integer|decimal|short_text|long_text|date|yes_no|consent",
       "label": "question text", "hint": "optional help", "required": true,
       "choices": [{"code": "snake_case_code", "label": "text"}],
       "min": null, "max": null, "relevantIf": null, "constraint": null, "constraintMessage": null}
    ]}
  ],
  "qualityRules": [
    {"id": "snake_case", "condition": "expression that is TRUE when answers look contradictory or implausible",
     "message": "what to check, may use {question_id} placeholders", "severity": "warning|error"}
  ]
}
Rules:
- Start with one consent question (type consent) that explains the study in plain words.
- Use 8 to 25 questions in 2 to 5 sections. Ask one thing per question, in neutral wording.
- Choice questions need at least two choices with unique codes.
- Set min and max on numeric questions where a range is obvious.
- Add 1 to 4 quality rules for answer combinations that contradict each other.
$EXPRESSIONS
    """.trimIndent()

    fun drafterPrompt(description: String): String = "Design a survey for this study:\n\n$description"

    fun retryPrompt(description: String, problems: List<String>): String = buildString {
        append(drafterPrompt(description))
        append("\n\nYour previous answer could not be used because of these problems:\n")
        problems.take(MAX_PROBLEMS).forEach { append("- ").append(it).append('\n') }
        append("Reply again with one corrected JSON object only.")
    }

    val suggesterSystem: String = """
You review survey questionnaires and propose quality rules that catch data-entry mistakes and
contradictory answers while the interview is still happening.
Reply with ONE JSON object and nothing else:
{"rules": [{"id": "snake_case", "condition": "expression", "message": "text with optional {question_id} placeholders", "severity": "warning|error"}]}
The condition must be TRUE when the answers look wrong. Propose at most 5 rules, and only rules that
involve two or more questions. Do not repeat existing rules.
$EXPRESSIONS
    """.trimIndent()

    fun suggesterPrompt(survey: Survey): String = buildString {
        append("Survey: ").append(survey.title).append('\n')
        append("Questions:\n")
        survey.questions.forEach { question ->
            append(
                "- "
            ).append(question.id).append(" (").append(question.type.name).append("): ").append(question.label)
            if (question.effectiveChoices.isNotEmpty()) {
                append(" choices: ").append(question.effectiveChoices.joinToString { "\"${it.code}\"=${it.label}" })
            }
            if (question.min != null || question.max != null) append(" range: ${question.min} to ${question.max}")
            append('\n')
        }
        if (survey.qualityRules.isNotEmpty()) {
            append("Existing rules:\n")
            survey.qualityRules.forEach { append("- ").append(it.condition).append('\n') }
        }
    }

    private const val MAX_PROBLEMS = 10
}
