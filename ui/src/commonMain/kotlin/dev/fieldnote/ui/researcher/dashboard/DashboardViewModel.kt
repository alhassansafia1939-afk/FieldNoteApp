package dev.fieldnote.ui.researcher.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.fieldnote.data.hub.DashboardStats
import dev.fieldnote.data.hub.Device
import dev.fieldnote.data.hub.HubStore
import dev.fieldnote.data.hub.HubSurveySummary
import dev.fieldnote.engine.export.CsvExporter
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.record.FlagReview
import dev.fieldnote.engine.record.ResponseRecord
import dev.fieldnote.engine.record.ReviewDecision
import dev.fieldnote.ui.researcher.ExportResult
import dev.fieldnote.ui.researcher.HubHost
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock

/** Filters of the flagged-responses list. */
public data class FlagFilter(val ruleId: String? = null, val collector: String? = null)

/** State of the dashboard. */
public data class DashboardState(
    val loading: Boolean = true,
    val surveys: List<HubSurveySummary> = emptyList(),
    val selectedId: String? = null,
    val survey: Survey? = null,
    val stats: DashboardStats? = null,
    val devices: List<Device> = emptyList(),
    val filter: FlagFilter = FlagFilter(),
    val export: ExportResult? = null,
    val exporting: Boolean = false,
)

private data class Selected(val survey: Survey?, val records: List<ResponseRecord>)

/** Progress, flagged responses and answer distributions of one survey, plus CSV export. */
@OptIn(ExperimentalCoroutinesApi::class)
public class DashboardViewModel(
    initialSurveyId: String?,
    private val store: HubStore,
    private val host: HubHost,
    private val clock: Clock,
) : ViewModel() {
    private val selectedId = MutableStateFlow(initialSurveyId)
    private val filter = MutableStateFlow(FlagFilter())
    private val exportState = MutableStateFlow<Pair<Boolean, ExportResult?>>(false to null)

    private val selected = combine(store.surveys, selectedId) { surveys, id ->
        id ?: surveys.firstOrNull {
            it.publishedVersion != null
        }?.id
    }
        .flatMapLatest { id ->
            if (id == null) {
                flowOf(Selected(null, emptyList()))
            } else {
                store.responses(id).map { records -> Selected(store.workingCopy(id), records) }
            }
        }

    /** The screen state. */
    public val state: StateFlow<DashboardState> = combine(
        combine(store.surveys, selectedId, selected) { surveys, id, current -> Triple(surveys, id, current) },
        store.reviews,
        store.devices,
        filter,
        exportState,
    ) { (surveys, id, current), reviews, devices, currentFilter, (exporting, export) ->
        val survey = current.survey
        DashboardState(
            loading = false,
            surveys = surveys,
            selectedId = id ?: survey?.id,
            survey = survey,
            stats = survey?.let { DashboardStats.compute(it, current.records, reviews) },
            devices = devices,
            filter = currentFilter,
            export = export,
            exporting = exporting,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DashboardState())

    /** Shows another survey. */
    public fun selectSurvey(id: String) {
        selectedId.value = id
        filter.value = FlagFilter()
        exportState.value = false to null
    }

    /** Filters flags by rule; `null` shows all. */
    public fun filterByRule(ruleId: String?): Unit = filter.update { it.copy(ruleId = ruleId) }

    /** Filters flags by enumerator; `null` shows all. */
    public fun filterByCollector(collector: String?): Unit = filter.update { it.copy(collector = collector) }

    /** Records the researcher's decision about a flag. */
    public fun review(responseId: String, ruleId: String, decision: ReviewDecision, note: String = "") {
        viewModelScope.launch { store.saveReview(FlagReview(responseId, ruleId, decision, note.trim(), clock.now())) }
    }

    /** Writes the data, codebook and flags CSV files. */
    public fun export() {
        val current = state.value
        val survey = current.survey ?: return
        exportState.value = true to null
        viewModelScope.launch {
            val records = store.responses(survey.id).first()
            val reviews = store.reviews.first()
            val result = host.export(survey.title, CsvExporter.export(survey, records, reviews))
            exportState.value = false to result
        }
    }

    /** Opens the export folder. */
    public fun openFolder(path: String): Unit = host.openFolder(path)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
