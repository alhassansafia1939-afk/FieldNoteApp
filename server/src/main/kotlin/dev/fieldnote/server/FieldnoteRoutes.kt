package dev.fieldnote.server

import dev.fieldnote.data.hub.Device
import dev.fieldnote.data.hub.HubResult
import dev.fieldnote.data.hub.HubService
import dev.fieldnote.engine.FieldnoteJson
import dev.fieldnote.engine.sync.ApiError
import dev.fieldnote.engine.sync.PairRequest
import dev.fieldnote.engine.sync.SelfFillSubmission
import dev.fieldnote.engine.sync.SyncApi
import dev.fieldnote.engine.sync.UploadBatch
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing

/**
 * Installs the Fieldnote API and the web self-fill app on a Ktor application.
 *
 * @param webResources classpath folder holding the built web app.
 */
public fun Application.fieldnoteModule(hub: HubService, webResources: String = WEB_RESOURCES) {
    install(ContentNegotiation) { json(FieldnoteJson) }
    install(StatusPages) {
        exception<BadRequestException> { call, _ ->
            call.respond(
                HttpStatusCode.BadRequest,
                ApiError("The request could not be read. Update the app and try again.")
            )
        }
    }
    routing {
        get(SyncApi.PING) { call.respondText("{\"ok\":true}", ContentType.Application.Json) }
        post(SyncApi.PAIR) { call.respondResult(hub.pair(call.receive<PairRequest>())) }
        get(SyncApi.SURVEYS) {
            val device = call.authenticated(hub) ?: return@get
            call.respond(hub.surveys(device))
        }
        post(SyncApi.RESPONSES) {
            val device = call.authenticated(hub) ?: return@post
            call.respondResult(hub.upload(device, call.receive<UploadBatch>()))
        }
        get(SyncApi.SELF_FILL_SURVEY) {
            val survey = hub.selfFillSurvey()
            if (survey == null) {
                call.respond(HttpStatusCode.NotFound, ApiError("No survey is open right now."))
            } else {
                call.respond(survey)
            }
        }
        post(SyncApi.SELF_FILL_RESPONSES) { call.respondResult(hub.submitSelfFill(call.receive<SelfFillSubmission>())) }
        get(SyncApi.PAIR_LINK_PATH) {
            call.respondText(PAIR_PAGE, ContentType.Text.Html)
        }
        webApp(webResources)
    }
}

private suspend fun ApplicationCall.authenticated(hub: HubService): Device? {
    val device = hub.authenticate(request.headers[SyncApi.AUTHORIZATION])
    if (device == null) {
        respond(
            HttpStatusCode.Unauthorized,
            ApiError("This device is not paired, or it was removed by the researcher.")
        )
    }
    return device
}

private suspend inline fun <reified T : Any> ApplicationCall.respondResult(result: HubResult<T>) {
    when (result) {
        is HubResult.Ok -> respond(result.value)
        is HubResult.Error -> respond(
            when (result.kind) {
                HubResult.Kind.BadRequest -> HttpStatusCode.BadRequest
                HubResult.Kind.Unauthorized -> HttpStatusCode.Unauthorized
                HubResult.Kind.NotFound -> HttpStatusCode.NotFound
            },
            ApiError(result.message),
        )
    }
}

private fun Route.webApp(resources: String) {
    get("/{path...}") {
        val path = call.parameters.getAll("path").orEmpty().joinToString("/").ifEmpty { "index.html" }
        val asset = WebAssets.load(resources, path)
        if (asset == null) {
            call.respond(HttpStatusCode.NotFound, ApiError("Not found"))
        } else {
            call.respondBytes(asset.bytes, asset.contentType)
        }
    }
}

private suspend fun ApplicationCall.respondBytes(bytes: ByteArray, contentType: ContentType) {
    respond(io.ktor.http.content.ByteArrayContent(bytes, contentType))
}

/** Classpath folder the web app is bundled into. */
public const val WEB_RESOURCES: String = "web"

private val PAIR_PAGE = """
    <!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width">
    <title>Fieldnote pairing</title></head>
    <body style="font-family: sans-serif; max-width: 32rem; margin: 3rem auto; padding: 0 1rem; line-height: 1.5">
    <h1>Pair with the Fieldnote app</h1>
    <p>This link is for enumerators' phones. Open the Fieldnote app on the phone and scan the QR code shown on the
    laptop, or paste this link into the app's pairing screen.</p>
    </body></html>
""".trimIndent()
