package dev.fieldnote.android

import android.app.Application
import android.os.Build
import dev.fieldnote.data.AndroidDatabases
import dev.fieldnote.data.enumerator.EnumeratorStore
import dev.fieldnote.data.sync.HubClient
import dev.fieldnote.data.sync.Syncer
import dev.fieldnote.ui.enumerator.EnumeratorDependencies
import kotlinx.coroutines.Dispatchers
import kotlin.time.Clock

/** Creates the app's dependencies once per process: the composition root on Android. */
class FieldnoteApplication : Application() {
    /** Everything the enumerator screens need. */
    val dependencies: EnumeratorDependencies by lazy {
        val clock = Clock.System
        val store = EnumeratorStore(AndroidDatabases.enumerator(this), Dispatchers.IO)
        EnumeratorDependencies(
            store = store,
            syncer = Syncer(store, HubClient(HubClient.createHttpClient()), clock),
            clock = clock,
            deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            qrScanner = { onResult, onCancel -> QrScannerScreen(onResult, onCancel) },
        )
    }
}
