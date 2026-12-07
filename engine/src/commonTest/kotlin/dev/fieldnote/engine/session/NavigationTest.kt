package dev.fieldnote.engine.session

import dev.fieldnote.engine.Fixtures
import dev.fieldnote.engine.model.Answer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NavigationTest {
    @Test
    fun startsOnTheFirstQuestion() {
        val driver = SessionDriver().expectAt("consent")
        assertFalse(driver.session.canGoBack)
        assertEquals(0f, driver.session.progress)
    }

    @Test
    fun movesForwardInOrder() {
        SessionDriver()
            .answerAndNext(Fixtures.yes).expectAt("respondent_id")
            .answerAndNext(Answer.Text("R-1")).expectAt("age")
            .answerAndNext(Fixtures.whole(40)).expectAt("marital")
    }

    @Test
    fun skipLogicSkipsIrrelevantQuestionsForward() {
        SessionDriver()
            .answerAndNext(Fixtures.yes)
            .answerAndNext(Answer.Text("R-1"))
            .answerAndNext(Fixtures.whole(40))
            .answerAndNext(Fixtures.choice("never"))
            .answerAndNext(Fixtures.no)
            .expectAt("household")
    }

    @Test
    fun skipLogicShowsRelevantQuestions() {
        SessionDriver()
            .answerAndNext(Fixtures.yes)
            .answerAndNext(Answer.Text("R-1"))
            .answerAndNext(Fixtures.whole(40))
            .answerAndNext(Fixtures.choice("never"))
            .answerAndNext(Fixtures.yes)
            .expectAt("phone_types")
    }

    @Test
    fun backReturnsThroughVisitedQuestionsOnly() {
        SessionDriver()
            .answerAndNext(Fixtures.yes)
            .answerAndNext(Answer.Text("R-1"))
            .answerAndNext(Fixtures.whole(40))
            .answerAndNext(Fixtures.choice("never"))
            .answerAndNext(Fixtures.no)
            .expectAt("household")
            .back().expectAt("owns_phone")
            .back().expectAt("marital")
    }

    @Test
    fun backSkipsQuestionsThatBecameIrrelevant() {
        val driver = SessionDriver().fillPerson(phone = true).expectAt("g1")
        driver.answerFor("owns_phone", Fixtures.no)
        driver.back().expectAt("children").back().expectAt("household").back().expectAt("owns_phone")
    }

    @Test
    fun changingAnAnswerReroutesForward() {
        SessionDriver()
            .fillPerson(phone = true)
            .goTo("owns_phone")
            .answerAndNext(Fixtures.no)
            .expectAt("household")
    }

    @Test
    fun skippedAnswersAreExcludedFromTheResult() {
        val driver = SessionDriver().fillPerson(phone = true).goTo("owns_phone").answer(Fixtures.no)
        assertTrue("phone_types" in driver.session.answers)
        assertFalse("phone_types" in driver.session.evaluation.relevantAnswers)
    }

    @Test
    fun reachesReviewAfterTheLastQuestion() {
        val driver = SessionDriver().fillPerson().fillGrid("1", "2", "1", "2")
        assertEquals(Position.Review, driver.session.position)
        assertEquals(1f, driver.session.progress)
        assertTrue(driver.session.canComplete)
        driver.back().expectAt("g4")
    }

    @Test
    fun goToOnlyAcceptsRelevantQuestions() {
        val driver = SessionDriver().fillPerson(phone = false)
        val before = driver.session
        driver.goTo("phone_types")
        assertEquals(before.position, driver.session.position)
    }

    @Test
    fun goToKeepsEarlierHistory() {
        val driver = SessionDriver().fillPerson().goTo("age").expectAt("age")
        assertEquals(listOf("consent", "respondent_id"), driver.session.history)
        driver.back().expectAt("respondent_id")
    }

    @Test
    fun progressGrowsAsTheInterviewAdvances() {
        val driver = SessionDriver().answerAndNext(Fixtures.yes)
        val first = driver.session.progress
        driver.answerAndNext(Answer.Text("R-1"))
        assertTrue(driver.session.progress > first)
    }

    @Test
    fun sectionRelevanceSkipsWholeSections() {
        val survey = Fixtures.survey.copy(
            qualityRules = emptyList(),
            sections = Fixtures.survey.sections.map {
                if (it.id == "s2") it.copy(relevantIf = "age >= 18") else it
            },
        )
        val driver = SessionDriver(survey).fillPerson(age = 16)
        assertEquals(Position.Review, driver.session.position)
    }
}
