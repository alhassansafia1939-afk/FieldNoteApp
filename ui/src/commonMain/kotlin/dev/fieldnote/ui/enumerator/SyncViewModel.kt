package dev.fieldnote.ui.enumerator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.fieldnote.data.enumerator.EnumeratorStore
import dev.fieldnote.data.sync.SyncProgress
import dev.fieldnote.data.sync.Syncer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Instant

/** State of the sync screen. */
public data class SyncState(
    val pendingCount: Long = 0,
    val lastSyncAt: Instant? = null,
    val hubAddress: String = "",
    val progress: SyncProgress? = null,
) {
    /** True while a sync is running. */
    val running: Boolean
        get() = progress != null && progress !is SyncProgress.Done && progress !is SyncProgress.Failed
}

/** Runs a sync and reports its progress. */
public class SyncViewModel(private val store: EnumeratorStore, private val syncer: Syncer) : ViewModel() {
    private val progress = MutableStateFlow<SyncProgress?>(null)
    private var job: Job? = null

    /** The screen state. */
    public val state: StateFlow<SyncState> = combine(
        store.pendingCount,
        store.pairing,
        progress
    ) { pending, pairing, current ->
        SyncState(pending, pairing?.lastSyncAt, pairing?.baseUrl.orEmpty(), current)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SyncState())

    /** Starts a sync unless one is already running. */
    public fun sync() {
        if (job?.isActive == true) return
        job = viewModelScope.launch { syncer.sync().collect { progress.value = it } }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
