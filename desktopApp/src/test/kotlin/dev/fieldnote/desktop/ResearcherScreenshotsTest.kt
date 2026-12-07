package dev.fieldnote.desktop

import dev.fieldnote.data.JvmDatabases
import dev.fieldnote.data.hub.HubService
import dev.fieldnote.data.hub.HubStore
import dev.fieldnote.engine.Ids
import dev.fieldnote.engine.model.Answer
import dev.fieldnote.engine.record.RecordOrigin
import dev.fieldnote.engine.record.ResponseRecords
import dev.fieldnote.engine.record.Source
import dev.fieldnote.engine.session.SessionMode
import dev.fieldnote.engine.session.SurveySession
import dev.fieldnote.engine.templates.SurveyTemplates
import dev.fieldnote.ui.researcher.ResearcherDependencies
import dev.fieldnote.ui.researcher.ResearcherPage
import dev.fieldnote.ui.researcher.ResearcherScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ResearcherScreenshotsTest {
    private val store = HubStore(JvmDatabases.inMemoryHub(), Dispatchers.IO, Clock.System)
    private val dependencies =
        ResearcherDependencies(store, HubService(store, "Lab laptop"), FakeHost(), FakeAi(), Clock.System)
    private val survey = SurveyTemplates.sample()

    private fun seed() = runBlocking {
        store.saveWorkingCopy(survey)
        store.publish(survey.id)
        val published = store.publishedSurveys().single()
        val people = listOf("Ama", "Kofi", "Esi")
        var now = Clock.System.now() - (3 * 24 * 60).minutes
        repeat(14) { index ->
            var session = SurveySession.start(published, SessionMode.Enumerator, now)
            val young = index % 5 == 0
            listOf(
                "consent" to Answer.Selected("yes"),
                "respondent_id" to Answer.Text("H-${100 + index}"),
                "age" to Answer.Whole(if (young) 16L else 25L + index * 3),
                "gender" to Answer.Selected(if (index % 2 == 0) "female" else "male"),
                "marital_status" to Answer.Selected(if (young) "married_20y" else listOf("never_married", "married_lt5", "married_5_19")[index % 3]),
                "household_size" to Answer.Whole(2L + index % 7),
                "children_under_5" to Answer.Whole((index % 2).toLong()),
                "water_source" to Answer.Selected(listOf("piped", "borehole", "well", "vendor")[index % 4]),
                "owns_phone" to Answer.Selected("no"),
                "sat_water" to Answer.Selected("${1 + index % 5}"),
                "sat_health" to Answer.Selected("${1 + (index + 1) % 5}"),
                "sat_school" to Answer.Selected("${1 + (index + 2) % 5}"),
                "sat_roads" to Answer.Selected("${1 + (index + 3) % 5}"),
            ).forEach { (id, answer) -> session = session.answer(id, answer) }
            if (young) session = session.confirm("age_vs_marriage", "Respondent showed a marriage certificate")
            repeat(published.questions.size) {
                now += 25.seconds
                session = session.next(now)
            }
            session = session.complete(now)
            val origin = RecordOrigin("device-${index % 3}", people[index % 3], Source.Enumerator)
            store.storeResponses(listOfNotNull(ResponseRecords.fromSession(session, Ids.newId(), origin, now)))
            now += (5 * 60).minutes
        }
    }

    private fun desk(name: String, page: ResearcherPage, builder: String? = null) = ScreenshotRenderer.render(
        name,
        width = 1440,
        height = 900,
        density = dev.fieldnote.ui.theme.Density.Desk,
    ) { ResearcherScreen(dependencies, page, builder) }

    @Test
    fun researcherScreens() {
        seed()
        assertTrue(desk("desktop-surveys", ResearcherPage.Surveys).length() > 0)
        desk("desktop-dashboard", ResearcherPage.Dashboard)
        desk("desktop-team", ResearcherPage.Team)
        desk("desktop-builder", ResearcherPage.Surveys, builder = survey.id)
        desk("desktop-settings", ResearcherPage.Settings)
    }
}
