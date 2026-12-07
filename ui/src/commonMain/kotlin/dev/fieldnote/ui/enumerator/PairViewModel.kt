package dev.fieldnote.ui.enumerator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.fieldnote.data.sync.ApiResult
import dev.fieldnote.data.sync.Syncer
import dev.fieldnote.engine.sync.PairingLink
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** State of the pairing screen. */
public data class PairState(
    val name: String = "",
    val link: String = "",
    val busy: Boolean = false,
    val error: String? = null,
) {
    /** True when both fields are filled in and nothing is running. */
    val canPair: Boolean get() = name.isNotBlank() && link.isNotBlank() && !busy
}

/** Pairs the phone with the laptop from a scanned or typed link. */
public class PairViewModel(private val syncer: Syncer, private val deviceName: String) : ViewModel() {
    private val mutableState = MutableStateFlow(PairState())

    /** The screen state. */
    public val state: StateFlow<PairState> = mutableState.asStateFlow()

    /** Updates the enumerator's name. */
    public fun onNameChange(name: String): Unit = mutableState.update { it.copy(name = name, error = null) }

    /** Updates the pairing link. */
    public fun onLinkChange(link: String): Unit = mutableState.update { it.copy(link = link, error = null) }

    /** Fills in a scanned link and pairs straight away when the name is known. */
    public fun onScanned(link: String) {
        onLinkChange(link)
        if (state.value.name.isNotBlank()) pair()
    }

    /** Pairs with the laptop. The app switches to the home screen once the pairing is stored. */
    public fun pair() {
        val current = state.value
        val link = PairingLink.parse(current.link)
        if (link == null) {
            mutableState.update {
                it.copy(
                    error = "That is not a Fieldnote pairing link. It looks like http://192.168.1.20:8080/pair?token=…"
                )
            }
            return
        }
        mutableState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val result = syncer.pair(link, current.name, deviceName)
            mutableState.update {
                it.copy(busy = false, error = (result as? ApiResult.Failure)?.error?.message)
            }
        }
    }
}
