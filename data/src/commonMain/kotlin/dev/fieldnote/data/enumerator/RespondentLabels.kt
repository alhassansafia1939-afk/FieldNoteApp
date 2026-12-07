package dev.fieldnote.data.enumerator

import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.session.AnswerFormatter

/** Derives the short label that identifies an interview in lists. */
public object RespondentLabels {
    /** The respondent id answer when the survey defines one, otherwise an empty string. */
    public fun of(survey: Survey, answers: Map<String, Answer>): String {
        val questionId = survey.settings.respondentIdQuestion ?: return ""
        val question = survey.question(questionId) ?: return ""
        return AnswerFormatter.display(question, answers[questionId]).trim()
    }
}
