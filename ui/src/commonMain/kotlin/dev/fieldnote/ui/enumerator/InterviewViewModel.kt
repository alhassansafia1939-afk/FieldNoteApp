package dev.fieldnote.ui.enumerator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.fieldnote.data.enumerator.Draft
import dev.fieldnote.data.enumerator.EnumeratorStore
import dev.fieldnote.data.enumerator.RespondentLabels
import dev.fieldnote.engine.record.RecordOrigin
import dev.fieldnote.engine.record.ResponseRecords
import dev.fieldnote.engine.record.Source
import dev.fieldnote.engine.session.Outcome
import dev.fieldnote.engine.session.Position
import dev.fieldnote.engine.session.SurveySession
import dev.fieldnote.ui.interview.InterviewAction
import dev.fieldnote.ui.interview.reduce
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Clock

/** The states of an interview screen. */
public sealed interface InterviewUiState {
    /** Reading the draft. */
    public data object Loading : InterviewUiState

    /** The draft or its survey is gone. */
    public data class Missing(val message: String) : InterviewUiState

    /** Interviewing. */
    public data class Active(val session: SurveySession) : InterviewUiState

    /** Saved as a finished interview. */
    public data class Finished(val outcome: Outcome, val flagCount: Int, val label: String) : InterviewUiState
}

/**
 * Runs one interview on the phone. The draft is saved after every action, so nothing is lost if
 * the battery dies, and finishing stores an append-only record and deletes the draft atomically.
 */
public class InterviewViewModel(
    private val draftId: String,
    private val store: EnumeratorStore,
    private val clock: Clock,
    private val newId: () -> String,
) : ViewModel() {
    private val mutableState = MutableStateFlow<InterviewUiState>(InterviewUiState.Loading)
    private var draft: Draft? = null

    /** The screen state. */
    public val state: StateFlow<InterviewUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val stored = store.draft(draftId)
        val survey = stored?.let { store.survey(it.surveyId, it.surveyVersion) }
        if (stored == null || survey == null) {
            mutableState.value = InterviewUiState.Missing("This interview could not be found. It may have been finished already.")
            return
        }
        draft = stored
        mutableState.value = InterviewUiState.Active(SurveySession.restore(survey, stored.snapshot).resume(clock.now()))
    }

    /** Applies an action and saves the draft, or finishes the interview. */
    public fun onAction(action: InterviewAction) {
        val active = state.value as? InterviewUiState.Active ?: return
        val updated = active.session.reduce(action, clock.now())
        mutableState.value = InterviewUiState.Active(updated)
        viewModelScope.launch {
            if (updated.position is Position.Finished) finish(updated) else save(updated)
        }
    }

    /** Stops the interview clock and saves, for example when the app goes to the background. */
    public fun pause() {
        val active = state.value as? InterviewUiState.Active ?: return
        val paused = active.session.pause(clock.now())
        mutableState.value = InterviewUiState.Active(paused)
        viewModelScope.launch { save(paused) }
    }

    /** Restarts the interview clock after [pause]. */
    public fun resume() {
        val active = state.value as? InterviewUiState.Active ?: return
        mutableState.value = InterviewUiState.Active(active.session.resume(clock.now()))
    }

    private suspend fun save(session: SurveySession) {
        val current = draft ?: return
        val now = clock.now()
        val label = RespondentLabels.of(session.survey, session.answers).ifEmpty { current.label }
        val updated = current.copy(snapshot = session.snapshot(now), label = label, updatedAt = now)
        draft = updated
        store.saveDraft(updated)
    }

    private suspend fun finish(session: SurveySession) {
        val current = draft ?: return
        val pairing = store.currentPairing()
        val now = clock.now()
        val previous = current.editOf?.let { store.record(it) }
        val origin = RecordOrigin(pairing?.deviceId.orEmpty(), pairing?.enumeratorName.orEmpty(), Source.Enumerator)
        val record = ResponseRecords.fromSession(session, newId(), origin, now, previous) ?: return
        val label = RespondentLabels.of(session.survey, record.answers)
        store.finish(current.id, record, label)
        mutableState.value = InterviewUiState.Finished(record.outcome, record.flags.size, label)
    }
}
