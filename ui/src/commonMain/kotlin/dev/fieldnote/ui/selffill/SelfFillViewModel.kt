package dev.fieldnote.ui.selffill

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.fieldnote.data.sync.ApiResult
import dev.fieldnote.data.sync.HubClient
import dev.fieldnote.engine.FieldnoteJson
import dev.fieldnote.engine.Ids
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.record.RecordOrigin
import dev.fieldnote.engine.record.ResponseRecord
import dev.fieldnote.engine.record.ResponseRecords
import dev.fieldnote.engine.record.Source
import dev.fieldnote.engine.session.Outcome
import dev.fieldnote.engine.session.Position
import dev.fieldnote.engine.session.SessionMode
import dev.fieldnote.engine.session.SessionSnapshot
import dev.fieldnote.engine.session.SurveySession
import dev.fieldnote.ui.interview.InterviewAction
import dev.fieldnote.ui.interview.reduce
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlin.time.Clock

/** Key-value storage that survives a page reload, such as the browser's `localStorage`. */
public interface DraftStorage {
    /** Reads [key]. */
    public fun load(key: String): String?

    /** Writes [key]. */
    public fun save(key: String, value: String)

    /** Deletes [key]. */
    public fun remove(key: String)
}

/** Everything the self-fill page needs. */
public class SelfFillDependencies(
    public val client: HubClient,
    public val baseUrl: String,
    public val storage: DraftStorage,
    public val clock: Clock,
)

/** The states of the self-fill page. */
public sealed interface SelfFillState {
    /** Fetching the survey from the laptop. */
    public data object Loading : SelfFillState

    /** No survey is open for self-fill. */
    public data object Closed : SelfFillState

    /** The laptop could not be reached. */
    public data class Unavailable(val message: String) : SelfFillState

    /** Filling in the form. */
    public data class Filling(val session: SurveySession) : SelfFillState

    /** Sending the answers. */
    public data object Submitting : SelfFillState

    /** The answers could not be sent; they are kept and can be sent again. */
    public data class SubmitFailed(val message: String) : SelfFillState

    /** Done. */
    public data class Submitted(val outcome: Outcome) : SelfFillState
}

/**
 * Runs a respondent's self-fill session in the browser. The draft is kept in [DraftStorage]
 * after every answer, and a finished response is kept there until the laptop accepts it.
 */
public class SelfFillViewModel(private val dependencies: SelfFillDependencies) : ViewModel() {
    private val mutableState = MutableStateFlow<SelfFillState>(SelfFillState.Loading)

    /** The page state. */
    public val state: StateFlow<SelfFillState> = mutableState.asStateFlow()

    init {
        load()
    }

    /** Loads the open survey, resuming a saved draft or resending a pending response. */
    public fun load() {
        mutableState.value = SelfFillState.Loading
        viewModelScope.launch {
            pendingRecord()?.let {
                submit(it)
                return@launch
            }
            when (val result = dependencies.client.selfFillSurvey(dependencies.baseUrl)) {
                is ApiResult.Failure -> mutableState.value = SelfFillState.Unavailable(result.error.message)
                is ApiResult.Success -> mutableState.value = result.value?.let { SelfFillState.Filling(startOrResume(it)) }
                    ?: SelfFillState.Closed
            }
        }
    }

    /** Applies an interview action and saves the draft. */
    public fun onAction(action: InterviewAction) {
        val filling = state.value as? SelfFillState.Filling ?: return
        val now = dependencies.clock.now()
        val updated = filling.session.reduce(action, now)
        if (updated.position is Position.Finished) {
            val record = ResponseRecords.fromSession(updated, Ids.newId(), RecordOrigin(browserId(), "Self-fill", Source.Self), now)
                ?: return
            dependencies.storage.save(PENDING_KEY, FieldnoteJson.encodeToString(ResponseRecord.serializer(), record))
            dependencies.storage.remove(DRAFT_KEY)
            viewModelScope.launch { submit(record) }
        } else {
            mutableState.value = SelfFillState.Filling(updated)
            dependencies.storage.save(
                DRAFT_KEY,
                FieldnoteJson.encodeToString(SessionSnapshot.serializer(), updated.snapshot(now))
            )
        }
    }

    /** Tries again to send a finished response. */
    public fun retrySubmit() {
        val record = pendingRecord() ?: return load()
        viewModelScope.launch { submit(record) }
    }

    private suspend fun submit(record: ResponseRecord) {
        mutableState.value = SelfFillState.Submitting
        val result = dependencies.client.submitSelfFill(
            dependencies.baseUrl,
            dev.fieldnote.engine.sync.SelfFillSubmission(record)
        )
        mutableState.value = when (result) {
            is ApiResult.Success -> {
                dependencies.storage.remove(PENDING_KEY)
                SelfFillState.Submitted(record.outcome)
            }
            is ApiResult.Failure -> SelfFillState.SubmitFailed(result.error.message)
        }
    }

    private fun startOrResume(survey: Survey): SurveySession {
        val now = dependencies.clock.now()
        val snapshot = dependencies.storage.load(DRAFT_KEY)?.let(::decodeSnapshot)
        return if (snapshot != null && snapshot.surveyId == survey.id && snapshot.surveyVersion == survey.version) {
            SurveySession.restore(survey, snapshot).resume(now)
        } else {
            SurveySession.start(survey, SessionMode.SelfFill, now)
        }
    }

    private fun pendingRecord(): ResponseRecord? = dependencies.storage.load(PENDING_KEY)?.let { json ->
        try {
            FieldnoteJson.decodeFromString(ResponseRecord.serializer(), json)
        } catch (_: SerializationException) {
            dependencies.storage.remove(PENDING_KEY)
            null
        }
    }

    private fun decodeSnapshot(json: String): SessionSnapshot? = try {
        FieldnoteJson.decodeFromString(SessionSnapshot.serializer(), json)
    } catch (_: SerializationException) {
        dependencies.storage.remove(DRAFT_KEY)
        null
    }

    private fun browserId(): String = dependencies.storage.load(BROWSER_KEY) ?: Ids.newId().also {
        dependencies.storage.save(BROWSER_KEY, it)
    }

    private companion object {
        const val DRAFT_KEY = "fieldnote.draft"
        const val PENDING_KEY = "fieldnote.pending"
        const val BROWSER_KEY = "fieldnote.browser"
    }
}
