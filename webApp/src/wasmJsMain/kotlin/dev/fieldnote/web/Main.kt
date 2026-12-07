package dev.fieldnote.web

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import dev.fieldnote.data.sync.HubClient
import dev.fieldnote.ui.selffill.SelfFillApp
import dev.fieldnote.ui.selffill.SelfFillDependencies
import kotlinx.browser.document
import kotlin.time.Clock

/** Entry point of the respondent self-fill page served by the laptop. */
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    document.getElementById("loading")?.remove()
    val body = requireNotNull(document.body) { "The page has no body" }
    val dependencies = SelfFillDependencies(
        client = HubClient(HubClient.createHttpClient()),
        baseUrl = BrowserStorage.origin(),
        storage = BrowserStorage,
        clock = Clock.System,
    )
    ComposeViewport(body) { SelfFillApp(dependencies) }
}
