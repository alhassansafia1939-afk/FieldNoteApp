package dev.fieldnote.ui.researcher.team

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.fieldnote.data.hub.Device
import dev.fieldnote.data.hub.HubService
import dev.fieldnote.data.hub.HubStore
import dev.fieldnote.data.hub.HubSurveySummary
import dev.fieldnote.engine.sync.PairingLink
import dev.fieldnote.ui.researcher.HubHost
import dev.fieldnote.ui.researcher.ServerStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** State of the team page. */
public data class TeamState(
    val server: ServerStatus = ServerStatus.Starting,
    val pairingToken: String? = null,
    val devices: List<Device> = emptyList(),
    val surveys: List<HubSurveySummary> = emptyList(),
    val selfFillSurveyId: String? = null,
) {
    /** The link encoded in the pairing QR code, when the server is reachable. */
    val pairingLink: PairingLink?
        get() {
            val base = (server as? ServerStatus.Running)?.baseUrl ?: return null
            return pairingToken?.let { PairingLink(base, it) }
        }

    /** The address respondents open for self-fill. */
    val selfFillUrl: String? get() = (server as? ServerStatus.Running)?.baseUrl?.let { "$it/" }

    /** Surveys that can be opened to respondents. */
    val publishedSurveys: List<HubSurveySummary> get() = surveys.filter { it.publishedVersion != null }
}

/** Pairs phones with one-time QR codes, lists and revokes devices, and opens surveys to respondents. */
public class TeamViewModel(
    private val store: HubStore,
    private val service: HubService,
    host: HubHost,
) : ViewModel() {
    private val token = MutableStateFlow<String?>(null)

    /** The screen state. */
    public val state: StateFlow<TeamState> = combine(
        host.server,
        token,
        store.devices,
        store.surveys,
        service.selfFillSurveyId
    ) {
            server, currentToken, devices, surveys, selfFill ->
        TeamState(server, currentToken, devices, surveys, selfFill)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), TeamState())

    init {
        newPairingCode()
        viewModelScope.launch {
            // A pairing code works once: show a fresh one as soon as a phone has used it.
            store.devices.map { it.size }.distinctUntilChanged().collect { newPairingCode() }
        }
    }

    /** Replaces the pairing QR code with a new one-time code. */
    public fun newPairingCode() {
        viewModelScope.launch { token.value = store.newPairingToken() }
    }

    /** Revokes a phone: its next sync is refused. */
    public fun revoke(deviceId: String) {
        viewModelScope.launch { store.revokeDevice(deviceId) }
    }

    /** Opens [surveyId] to respondents, or closes self-fill when `null`. */
    public fun setSelfFill(surveyId: String?) {
        viewModelScope.launch { service.setSelfFillSurvey(surveyId) }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
