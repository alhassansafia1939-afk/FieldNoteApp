package dev.fieldnote.ui.enumerator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.fieldnote.data.enumerator.Draft
import dev.fieldnote.data.enumerator.EnumeratorStore
import dev.fieldnote.data.enumerator.InterviewSummary
import dev.fieldnote.data.enumerator.Pairing
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.session.SessionMode
import dev.fieldnote.engine.session.SurveySession
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Clock

/** Everything on the enumerator's home screen. */
public data class HomeState(
    val loading: Boolean = true,
    val pairing: Pairing? = null,
    val surveys: List<Survey> = emptyList(),
    val drafts: List<Draft> = emptyList(),
    val interviews: List<InterviewSummary> = emptyList(),
    val pendingCount: Long = 0,
) {
    /** Finished interviews not yet on the laptop. */
    val waiting: List<InterviewSummary> get() = interviews.filter { it.syncedAt == null }

    /** Finished interviews already on the laptop. */
    val synced: List<InterviewSummary> get() = interviews.filter { it.syncedAt != null }

    /** Title of a survey by id, for list rows. */
    public fun surveyTitle(id: String): String = surveys.firstOrNull { it.id == id }?.title ?: "Survey"
}

/** The enumerator's home: surveys to start, drafts to resume and interviews to sync. */
public class HomeViewModel(
    private val store: EnumeratorStore,
    private val clock: Clock,
    private val newId: () -> String,
) : ViewModel() {
    /** The screen state. */
    public val state: StateFlow<HomeState> = combine(
        store.pairing,
        store.surveys,
        store.drafts,
        store.interviews,
        store.pendingCount,
    ) { pairing, surveys, drafts, interviews, pending ->
        HomeState(false, pairing, surveys, drafts, interviews, pending)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), HomeState())

    /** Starts a new interview of [survey] and passes the new draft id to [open]. */
    public fun startInterview(survey: Survey, open: (String) -> Unit) {
        viewModelScope.launch {
            val now = clock.now()
            val known = store.knownRespondentIds(survey.id, exceptResponseId = null)
            val session = SurveySession.start(survey, SessionMode.Enumerator, now, known)
            val draft = Draft(newId(), survey.id, survey.version, null, "", session.snapshot(now), now)
            store.saveDraft(draft)
            open(draft.id)
        }
    }

    /**
     * Starts editing a finished interview. The original record is kept; finishing the edit saves
     * a new version with the same response id.
     */
    public fun editInterview(recordId: String, open: (String) -> Unit) {
        viewModelScope.launch {
            val record = store.record(recordId) ?: return@launch
            val survey = store.survey(record.surveyId, record.surveyVersion) ?: return@launch
            val now = clock.now()
            val known = store.knownRespondentIds(survey.id, exceptResponseId = record.responseId)
            val session = SurveySession.start(survey, SessionMode.Enumerator, now, known, record.answers)
            val draft = Draft(newId(), survey.id, survey.version, record.id, "Edit", session.snapshot(now), now)
            store.saveDraft(draft)
            open(draft.id)
        }
    }

    /** Discards a draft. */
    public fun deleteDraft(id: String) {
        viewModelScope.launch { store.deleteDraft(id) }
    }

    /** Forgets the pairing so the phone can pair with another laptop. Data stays on the phone. */
    public fun unpair() {
        viewModelScope.launch { store.unpair() }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
