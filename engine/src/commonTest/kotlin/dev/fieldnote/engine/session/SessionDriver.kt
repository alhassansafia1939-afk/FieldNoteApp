package dev.fieldnote.engine.session

import dev.fieldnote.engine.Fixtures
import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.model.Survey
import kotlin.test.assertEquals
import kotlin.time.Instant

/** Drives a session through answers with a simulated clock advancing 10 s per action. */
class SessionDriver(
    survey: Survey = Fixtures.survey,
    mode: SessionMode = SessionMode.Enumerator,
    knownIds: Set<String> = emptySet(),
) {
    var seconds = 0L
        private set
    var session: SurveySession = SurveySession.start(survey, mode, Fixtures.at(0), knownIds)
        private set

    fun now(): Instant = Fixtures.at(seconds)

    private fun tick(): Instant {
        seconds += STEP_SECONDS
        return now()
    }

    fun answer(answer: Answer?): SessionDriver = apply {
        val id = requireNotNull(session.currentQuestion) { "not on a question" }.id
        session = session.answer(id, answer)
    }

    fun answerFor(questionId: String, answer: Answer?): SessionDriver = apply {
        session = session.answer(questionId, answer)
    }

    fun next(): SessionDriver = apply { session = session.next(tick()) }

    fun back(): SessionDriver = apply { session = session.back(tick()) }

    fun goTo(id: String): SessionDriver = apply { session = session.goTo(id, tick()) }

    fun answerAndNext(answer: Answer?): SessionDriver = answer(answer).next()

    fun confirm(flagId: String, note: String): SessionDriver = apply { session = session.confirm(flagId, note) }

    fun complete(): SessionDriver = apply { session = session.complete(tick()) }

    fun expectAt(questionId: String): SessionDriver = apply {
        assertEquals(Position.Asking(questionId), session.position)
    }

    /** Answers consent .. children with plausible values (age 40, married 20y, phone yes, smart). */
    fun fillPerson(age: Long = 40, phone: Boolean = true): SessionDriver = apply {
        answerAndNext(Fixtures.yes)
        answerAndNext(Answer.Text("R-1"))
        answerAndNext(Fixtures.whole(age))
        answerAndNext(Fixtures.choice("married_20y"))
        if (phone) {
            answerAndNext(Fixtures.yes)
            answerAndNext(Answer.MultiSelected(listOf("smart")))
        } else {
            answerAndNext(Fixtures.no)
        }
        answerAndNext(Fixtures.whole(4))
        answerAndNext(Fixtures.whole(1))
    }

    fun fillGrid(vararg codes: String): SessionDriver = apply {
        codes.forEach { answerAndNext(Fixtures.choice(it)) }
    }

    companion object {
        const val STEP_SECONDS = 10L
    }
}
