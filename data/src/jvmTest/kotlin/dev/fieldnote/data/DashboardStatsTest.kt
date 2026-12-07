package dev.fieldnote.data

import dev.fieldnote.data.hub.DashboardStats
import dev.fieldnote.data.hub.Distribution
import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.record.FlagReview
import dev.fieldnote.engine.record.ReviewDecision
import dev.fieldnote.engine.record.Source
import dev.fieldnote.engine.session.Outcome
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.days

class DashboardStatsTest {
    private val clock = TestClock()

    @Test
    fun countsLatestRevisionsCollectorsDaysAndFlags() {
        val first = TestData.completedRecord(deviceId = "a", respondentId = "H-1", clock = clock)
        val edited = first.copy(
            id = "edit",
            revision = 2,
            answers = first.answers + ("age" to Answer.Whole(40)),
            flags = emptyList()
        )
        clock.advance(1.days)
        val second = TestData.completedRecord(deviceId = "a", respondentId = "H-2", clock = clock)
        val self = TestData.completedRecord(deviceId = "web", source = Source.Self, respondentId = "S-1", clock = clock)
        val refused = second.copy(
            id = "r",
            responseId = "r",
            outcome = Outcome.Refused,
            answers = mapOf("consent" to Answer.Selected("no")),
            flags = emptyList()
        )
        val review = FlagReview(second.responseId, "age_vs_marriage", ReviewDecision.Accepted, "", clock.now)

        val stats = DashboardStats.compute(
            TestData.survey,
            listOf(first, edited, second, self, refused),
            listOf(review),
            TimeZone.UTC
        )

        assertEquals(3, stats.completed)
        assertEquals(1, stats.refused)
        assertEquals(100, stats.target)
        assertEquals(2, stats.flaggedResponses)
        assertEquals(1, stats.selfFilled)
        assertEquals(listOf("Ama", "Self-fill"), stats.collectors.map { it.collector })
        assertEquals(1, stats.collectors.first().refused)
        assertEquals(listOf(1, 2), stats.perDay.map { it.count })
        assertEquals(2, stats.flags.size)
        assertEquals(null, stats.flags.first().review)
        assertEquals("S-1", stats.flags.first().respondent)
        val age = assertIs<Distribution.Numbers>(stats.distributions.first { it.questionId == "age" })
        assertEquals(15.0, age.min)
        assertEquals(40.0, age.max)
        val water = assertIs<Distribution.Choices>(stats.distributions.first { it.questionId == "water_source" })
        assertEquals(3, water.counts.first { it.first.startsWith("Piped") }.second)
    }
}
