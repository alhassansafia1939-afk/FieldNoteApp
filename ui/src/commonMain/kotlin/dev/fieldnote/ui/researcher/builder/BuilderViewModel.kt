package dev.fieldnote.ui.researcher.builder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.fieldnote.data.hub.HubStore
import dev.fieldnote.data.hub.PublishResult
import dev.fieldnote.engine.ai.SuggestionResult
import dev.fieldnote.engine.design.SurveyEdits
import dev.fieldnote.engine.design.SurveyValidator
import dev.fieldnote.engine.model.QualityRule
import dev.fieldnote.engine.model.Question
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.model.SurveySettings
import dev.fieldnote.engine.session.Position
import dev.fieldnote.engine.session.SessionMode
import dev.fieldnote.engine.session.SurveySession
import dev.fieldnote.ui.interview.InterviewAction
import dev.fieldnote.ui.interview.reduce
import dev.fieldnote.ui.researcher.AiAssistant
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock

/** What the builder's editor pane shows. */
public sealed interface Selection {
    /** Title, description and survey-wide settings. */
    public data object Details : Selection

    /** One section's title and skip condition. */
    public data class SectionItem(val id: String) : Selection

    /** One question. */
    public data class QuestionItem(val id: String) : Selection

    /** The quality rules. */
    public data object Rules : Selection
}

/** State of the builder. */
public data class BuilderState(
    val survey: Survey? = null,
    val missing: Boolean = false,
    val selection: Selection = Selection.Details,
    val issues: List<SurveyValidator.Issue> = emptyList(),
    val saved: Boolean = true,
    val preview: SurveySession? = null,
    val message: String? = null,
    val suggesting: Boolean = false,
    val aiAvailable: Boolean = false,
) {
    /** Number of blocking design errors. */
    val errorCount: Int get() = issues.count { it.isError }

    /** True when anything in the survey is still labelled as AI-generated. */
    val hasAiItems: Boolean
        get() = survey?.let { current ->
            current.questions.any {
                it.aiGenerated
            } || current.qualityRules.any { it.aiGenerated }
        } ?: false
}

/**
 * Edits one survey. Every change is validated with the shared engine, saved automatically, and
 * reflected immediately in a live preview that runs the same interview the phones run.
 */
@Suppress("TooManyFunctions")
public class BuilderViewModel(
    private val surveyId: String,
    private val store: HubStore,
    private val ai: AiAssistant,
    private val clock: Clock,
) : ViewModel() {
    private val mutableState = MutableStateFlow(BuilderState())
    private var saveJob: Job? = null

    /** The screen state. */
    public val state: StateFlow<BuilderState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            val survey = store.workingCopy(surveyId)
            if (survey == null) {
                mutableState.update { it.copy(missing = true) }
            } else {
                mutableState.update {
                    it.copy(
                        survey = survey,
                        issues = SurveyValidator.validate(survey),
                        preview = SurveySession.start(survey, SessionMode.Enumerator, clock.now()),
                        aiAvailable = ai.ruleSuggester() != null,
                    )
                }
            }
        }
    }

    /** Shows [selection] in the editor pane. */
    public fun select(selection: Selection): Unit = mutableState.update { it.copy(selection = selection) }

    /** Updates the title, description or settings. */
    public fun updateDetails(title: String? = null, description: String? = null, settings: SurveySettings? = null) {
        edit { survey ->
            survey.copy(
                title = title ?: survey.title,
                description = description ?: survey.description,
                settings = settings ?: survey.settings,
            )
        }
    }

    /** Adds a question of [type] to [sectionId] and selects it. */
    public fun addQuestion(sectionId: String, type: QuestionType) {
        val survey = state.value.survey ?: return
        val (updated, id) = SurveyEdits.addQuestion(survey, sectionId, type)
        apply(updated, Selection.QuestionItem(id))
    }

    /** Changes the question [id]. */
    public fun updateQuestion(
        id: String,
        transform: (Question) -> Question
    ): Unit = edit { SurveyEdits.updateQuestion(it, id, transform) }

    /** Renames the question [oldId], updating every reference. */
    public fun renameQuestion(oldId: String, newId: String) {
        val survey = state.value.survey ?: return
        val renamed = SurveyEdits.renameQuestion(survey, oldId, newId)
        if (renamed !== survey) apply(renamed, Selection.QuestionItem(newId))
    }

    /** Moves the question [id] up or down. */
    public fun moveQuestion(id: String, delta: Int): Unit = edit { SurveyEdits.moveQuestion(it, id, delta) }

    /** Deletes the question [id]. */
    public fun removeQuestion(id: String) {
        val survey = state.value.survey ?: return
        apply(SurveyEdits.removeQuestion(survey, id), Selection.Details)
    }

    /** Adds a section and selects it. */
    public fun addSection() {
        val survey = state.value.survey ?: return
        val (updated, id) = SurveyEdits.addSection(survey)
        apply(updated, Selection.SectionItem(id))
    }

    /** Renames a section. */
    public fun renameSection(id: String, title: String): Unit = edit { SurveyEdits.renameSection(it, id, title) }

    /** Sets a section's skip condition. */
    public fun setSectionRelevance(
        id: String,
        relevantIf: String
    ): Unit = edit { SurveyEdits.setSectionRelevance(it, id, relevantIf) }

    /** Deletes a section with its questions. */
    public fun removeSection(id: String) {
        val survey = state.value.survey ?: return
        apply(SurveyEdits.removeSection(survey, id), Selection.Details)
    }

    /** Adds an empty quality rule. */
    public fun addRule(): Unit = edit { SurveyEdits.addRule(it).first }

    /** Changes the rule [id]. */
    public fun updateRule(
        id: String,
        transform: (QualityRule) -> QualityRule
    ): Unit = edit { SurveyEdits.updateRule(it, id, transform) }

    /** Deletes the rule [id]. */
    public fun removeRule(id: String): Unit = edit { SurveyEdits.removeRule(it, id) }

    /** Accepts every AI-generated item as reviewed. */
    public fun acceptAiItems(): Unit = edit { SurveyEdits.acceptAll(it) }

    /** Asks the AI for quality rules that are not in the survey yet. */
    public fun suggestRules() {
        val suggester = ai.ruleSuggester() ?: return
        val survey = state.value.survey ?: return
        mutableState.update { it.copy(suggesting = true, message = null) }
        viewModelScope.launch {
            val message = when (val result = suggester.suggest(survey)) {
                is SuggestionResult.Failure -> result.message
                is SuggestionResult.Success -> {
                    val current = state.value.survey ?: survey
                    apply(SurveyEdits.addRules(current, result.rules), Selection.Rules)
                    val discarded = if (result.discarded > 0) " ${result.discarded} invalid suggestion(s) were discarded." else ""
                    if (result.rules.isEmpty()) {
                        "The AI had no new rules to suggest.$discarded"
                    } else {
                        "Added ${result.rules.size} suggested rule(s), labelled AI until you review them.$discarded"
                    }
                }
            }
            mutableState.update { it.copy(suggesting = false, message = message) }
        }
    }

    /** Publishes the survey so phones download it at their next sync. */
    public fun publish() {
        viewModelScope.launch {
            saveJob?.join()
            state.value.survey?.let { store.saveWorkingCopy(it) }
            val message = when (val result = store.publish(surveyId)) {
                is PublishResult.Published -> {
                    store.workingCopy(
                        surveyId
                    )?.let { published -> mutableState.update { it.copy(survey = published) } }
                    "Published version ${result.version}. Phones download it at their next sync."
                }
                is PublishResult.Invalid -> "Fix ${result.errors.size} error(s) before publishing: ${result.errors.first()}"
                PublishResult.NotFound -> "This survey no longer exists."
            }
            mutableState.update { it.copy(message = message, saved = true) }
        }
    }

    /** Clears the message banner. */
    public fun dismissMessage(): Unit = mutableState.update { it.copy(message = null) }

    /** Sends an action to the live preview. */
    public fun onPreviewAction(action: InterviewAction) {
        val preview = state.value.preview ?: return
        val updated = preview.reduce(action, clock.now())
        mutableState.update { it.copy(preview = updated) }
    }

    /** Restarts the preview from the first question. */
    public fun restartPreview() {
        val survey = state.value.survey ?: return
        mutableState.update { it.copy(preview = SurveySession.start(survey, SessionMode.Enumerator, clock.now())) }
    }

    private fun edit(transform: (Survey) -> Survey) {
        val survey = state.value.survey ?: return
        apply(transform(survey), state.value.selection)
    }

    private fun apply(survey: Survey, selection: Selection) {
        mutableState.update {
            it.copy(
                survey = survey,
                selection = selection,
                issues = SurveyValidator.validate(survey),
                saved = false,
                preview = refreshPreview(it.preview, survey),
            )
        }
        scheduleSave(survey)
    }

    /** Keeps the preview's answers and position when the design changes, so edits show up in place. */
    private fun refreshPreview(previous: SurveySession?, survey: Survey): SurveySession {
        val now = clock.now()
        val answers = previous?.answers.orEmpty().filterKeys { survey.question(it) != null }
        val restarted = SurveySession.start(survey, SessionMode.Enumerator, now, answers = answers)
        val current = (previous?.position as? Position.Asking)?.questionId ?: return restarted
        return restarted.goTo(current, now)
    }

    private fun scheduleSave(survey: Survey) {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_DELAY_MILLIS)
            store.saveWorkingCopy(survey)
            mutableState.update { if (it.survey == survey) it.copy(saved = true) else it }
        }
    }

    private companion object {
        const val SAVE_DELAY_MILLIS = 400L
    }
}
