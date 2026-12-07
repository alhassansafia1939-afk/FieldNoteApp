package dev.fieldnote.ui.researcher.surveys

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.fieldnote.data.hub.HubStore
import dev.fieldnote.data.hub.HubSurveySummary
import dev.fieldnote.data.hub.PublishResult
import dev.fieldnote.engine.ai.DraftResult
import dev.fieldnote.engine.model.Question
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Section
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.templates.SurveyTemplate
import dev.fieldnote.engine.templates.SurveyTemplates
import dev.fieldnote.ui.researcher.AiAssistant
import dev.fieldnote.ui.researcher.AiStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Progress of an AI draft. */
public sealed interface DraftingState {
    /** Not drafting. */
    public data object Idle : DraftingState

    /** Waiting for the model. */
    public data object Working : DraftingState

    /** The draft failed; [message] explains why. Templates remain available. */
    public data class Failed(val message: String) : DraftingState
}

/** State of the surveys list. */
public data class SurveysState(
    val loading: Boolean = true,
    val surveys: List<HubSurveySummary> = emptyList(),
    val ai: AiStatus = AiStatus.Detecting,
    val drafting: DraftingState = DraftingState.Idle,
    val message: String? = null,
)

/** Lists surveys and creates new ones from a template, from scratch or with AI. */
public class SurveysViewModel(
    private val store: HubStore,
    private val ai: AiAssistant,
    private val newId: () -> String,
) : ViewModel() {
    private val drafting = MutableStateFlow<DraftingState>(DraftingState.Idle)
    private val message = MutableStateFlow<String?>(null)
    private var draftJob: Job? = null

    /** The screen state. */
    public val state: StateFlow<SurveysState> = combine(
        store.surveys,
        ai.status,
        drafting,
        message
    ) { surveys, status, draft, note ->
        SurveysState(false, surveys, status, draft, note)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SurveysState())

    /** Creates a survey from [template] and opens it. */
    public fun createFromTemplate(template: SurveyTemplate, open: (String) -> Unit) {
        save(SurveyTemplates.create(template, newId()), open)
    }

    /** Creates an empty survey with a consent question and opens it. */
    public fun createBlank(open: (String) -> Unit) {
        val consent = Question(
            id = "consent",
            type = QuestionType.Consent,
            label = "Consent to take part",
            hint = "Read aloud: explain the study, that taking part is voluntary, and ask for agreement.",
        )
        save(Survey(newId(), "Untitled survey", sections = listOf(Section("intro", "Consent", listOf(consent)))), open)
    }

    /** Drafts a survey with AI from a plain-language [description]; opens it when done. */
    public fun draftWithAi(description: String, open: (String) -> Unit) {
        val drafter = ai.drafter()
        if (drafter == null) {
            drafting.value = DraftingState.Failed("No AI model is available. Start from a template instead.")
            return
        }
        drafting.value = DraftingState.Working
        draftJob = viewModelScope.launch {
            when (val result = drafter.draft(description)) {
                is DraftResult.Failure -> drafting.value = DraftingState.Failed(result.message)
                is DraftResult.Success -> {
                    drafting.value = DraftingState.Idle
                    val fixes = if (result.repairs.isEmpty()) "" else " ${result.repairs.size} automatic fix(es) applied."
                    message.value = "AI draft ready. Every AI item is labelled until you edit or accept it.$fixes"
                    save(result.survey, open)
                }
            }
        }
    }

    /** Stops a running AI draft. */
    public fun cancelDraft() {
        draftJob?.cancel()
        drafting.value = DraftingState.Idle
    }

    /** Clears the AI error. */
    public fun dismissDraftError() {
        drafting.value = DraftingState.Idle
    }

    /** Publishes the working copy of [id] so phones download it at their next sync. */
    public fun publish(id: String) {
        viewModelScope.launch {
            message.value = when (val result = store.publish(id)) {
                is PublishResult.Published -> "Published version ${result.version}. Phones get it at their next sync."
                is PublishResult.Invalid -> "Not published: ${result.errors.first()}"
                PublishResult.NotFound -> "That survey no longer exists."
            }
        }
    }

    /** Deletes a survey with all its responses. */
    public fun delete(id: String) {
        viewModelScope.launch { store.deleteSurvey(id) }
    }

    /** Clears the message banner. */
    public fun dismissMessage(): Unit = message.update { null }

    private fun save(survey: Survey, open: (String) -> Unit) {
        viewModelScope.launch {
            store.saveWorkingCopy(survey)
            open(survey.id)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
