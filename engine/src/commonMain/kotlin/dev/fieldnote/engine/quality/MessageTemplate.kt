package dev.fieldnote.engine.quality

import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.session.AnswerFormatter

/**
 * Fills `{question_id}` placeholders in rule messages with readable answers, so a flag can say
 * "Age is 15 but marital status says married for 20+ years".
 */
public object MessageTemplate {
    private val placeholder = Regex("""\{([A-Za-z_][A-Za-z0-9_]*)\}""")

    /** Replaces placeholders in [message]; unknown or unanswered questions become "(no answer)". */
    public fun render(message: String, survey: Survey, answers: Map<String, Answer>): String =
        placeholder.replace(message) { match ->
            val id = match.groupValues[1]
            val question = survey.question(id) ?: return@replace match.value
            AnswerFormatter.display(question, answers[id]).ifEmpty { "(no answer)" }
        }
}
