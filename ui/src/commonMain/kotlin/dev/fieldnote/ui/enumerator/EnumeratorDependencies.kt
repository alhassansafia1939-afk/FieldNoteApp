package dev.fieldnote.ui.enumerator

import androidx.compose.runtime.Composable
import dev.fieldnote.data.enumerator.EnumeratorStore
import dev.fieldnote.data.sync.Syncer
import dev.fieldnote.engine.Ids
import kotlin.time.Clock

/** Shows a camera QR scanner; calls [onResult] with the scanned text or [onCancel]. */
public typealias QrScanner = @Composable (onResult: (String) -> Unit, onCancel: () -> Unit) -> Unit

/**
 * Everything the enumerator app needs, created once by each platform's entry point and passed
 * down by constructor injection (no service locator, no global singletons).
 *
 * @property deviceName shown on the laptop's team screen, such as "Pixel 7".
 * @property qrScanner the platform's camera scanner, or `null` where there is none.
 */
public class EnumeratorDependencies(
    public val store: EnumeratorStore,
    public val syncer: Syncer,
    public val clock: Clock,
    public val deviceName: String,
    public val qrScanner: QrScanner?,
    public val newId: () -> String = Ids::newId,
)
