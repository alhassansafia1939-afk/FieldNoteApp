package dev.fieldnote.ui.interview

import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.session.SurveySession
import kotlin.time.Instant

/** Everything a person can do during an interview. Screens emit these; hosts apply them. */
public sealed interface InterviewAction {
    /** Set or clear the answer to [questionId]. */
    public data class SetAnswer(val questionId: String, val answer: Answer?) : InterviewAction

    /** Go to the next question. */
    public data object Next : InterviewAction

    /** Go back one question. */
    public data object Back : InterviewAction

    /** Jump to a question, for example to correct an answer involved in a flag. */
    public data class GoTo(val questionId: String) : InterviewAction

    /** Confirm a flag as correct with a note. */
    public data class Confirm(val flagId: String, val note: String) : InterviewAction

    /** The respondent declined consent. */
    public data object Decline : InterviewAction

    /** Finish the interview from the review screen. */
    public data object Complete : InterviewAction
}

/** Applies an [InterviewAction] to a session: the single place where interview state changes. */
public fun SurveySession.reduce(action: InterviewAction, now: Instant): SurveySession = when (action) {
    is InterviewAction.SetAnswer -> answer(action.questionId, action.answer)
    InterviewAction.Next -> next(now)
    InterviewAction.Back -> back(now)
    is InterviewAction.GoTo -> goTo(action.questionId, now)
    is InterviewAction.Confirm -> confirm(action.flagId, action.note)
    InterviewAction.Decline -> decline(now)
    InterviewAction.Complete -> complete(now)
}
