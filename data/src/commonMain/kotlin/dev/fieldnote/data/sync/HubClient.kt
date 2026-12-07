package dev.fieldnote.data.sync

import dev.fieldnote.engine.FieldnoteJson
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.sync.ApiError
import dev.fieldnote.engine.sync.PairRequest
import dev.fieldnote.engine.sync.PairResponse
import dev.fieldnote.engine.sync.SelfFillSubmission
import dev.fieldnote.engine.sync.SurveyList
import dev.fieldnote.engine.sync.SyncApi
import dev.fieldnote.engine.sync.UploadBatch
import dev.fieldnote.engine.sync.UploadResult
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlin.coroutines.cancellation.CancellationException

/**
 * Talks to the laptop hub over the [SyncApi] contract. Every call returns an [ApiResult]
 * instead of throwing, so screens can always show a clear message.
 */
public class HubClient(private val http: HttpClient) {
    /** Pairs this device with the hub at [baseUrl]. */
    public suspend fun pair(baseUrl: String, request: PairRequest): ApiResult<PairResponse> = call(
        onUnauthorized = SyncError.PairingCodeInvalid,
    ) {
        http.post(baseUrl + SyncApi.PAIR) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.decode<PairResponse>()
    }

    /** Downloads the published surveys. */
    public suspend fun surveys(baseUrl: String, token: String): ApiResult<SurveyList> = call {
        http.get(baseUrl + SyncApi.SURVEYS) { bearer(token) }.decode<SurveyList>()
    }

    /** Uploads one batch of responses. */
    public suspend fun upload(baseUrl: String, token: String, batch: UploadBatch): ApiResult<UploadResult> = call {
        http.post(baseUrl + SyncApi.RESPONSES) {
            bearer(token)
            contentType(ContentType.Application.Json)
            setBody(batch)
        }.decode<UploadResult>()
    }

    /** Fetches the survey open for self-fill, or `null` when none is open. */
    public suspend fun selfFillSurvey(baseUrl: String): ApiResult<Survey?> = call {
        val response = http.get(baseUrl + SyncApi.SELF_FILL_SURVEY)
        if (response.status == HttpStatusCode.NotFound) Outcome.Ok(null) else response.decode<Survey>()
    }

    /** Submits a self-filled response. */
    public suspend fun submitSelfFill(baseUrl: String, submission: SelfFillSubmission): ApiResult<UploadResult> = call {
        http.post(baseUrl + SyncApi.SELF_FILL_RESPONSES) {
            contentType(ContentType.Application.Json)
            setBody(submission)
        }.decode<UploadResult>()
    }

    private fun io.ktor.client.request.HttpRequestBuilder.bearer(token: String) {
        header(SyncApi.AUTHORIZATION, "Bearer $token")
    }

    private sealed interface Outcome<out T> {
        data class Ok<T>(val value: T) : Outcome<T>

        data class Status(val status: HttpStatusCode, val message: String) : Outcome<Nothing>
    }

    private suspend inline fun <reified T> HttpResponse.decode(): Outcome<T> = if (status.isSuccess()) {
        Outcome.Ok(body<T>())
    } else {
        val message = runCatching { body<ApiError>().message }.getOrNull() ?: "The laptop answered ${status.value}"
        Outcome.Status(status, message)
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun <T> call(
        onUnauthorized: SyncError = SyncError.NotAuthorized,
        block: suspend () -> Outcome<T>,
    ): ApiResult<T> = try {
        when (val outcome = block()) {
            is Outcome.Ok -> ApiResult.Success(outcome.value)
            is Outcome.Status -> ApiResult.Failure(
                if (outcome.status == HttpStatusCode.Unauthorized) {
                    onUnauthorized
                } else {
                    SyncError.Server(
                        outcome.message
                    )
                },
            )
        }
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: Exception) {
        // Network failures surface as different exception types on each platform
        // (IOException on JVM, NSError wrappers on iOS, fetch errors on the web).
        ApiResult.Failure(
            if (isUnreachable(exception)) SyncError.Unreachable else SyncError.Server(describe(exception))
        )
    }

    private fun isUnreachable(exception: Exception): Boolean =
        exception !is io.ktor.serialization.ContentConvertException &&
            exception !is kotlinx.serialization.SerializationException

    private fun describe(exception: Exception): String =
        "The laptop sent an answer this app could not read (${exception.message.orEmpty().take(MAX_MESSAGE)}). " +
            "Update the app on both devices."

    public companion object {
        private const val MAX_MESSAGE = 120
        private const val CONNECT_TIMEOUT_MILLIS = 5_000L
        private const val REQUEST_TIMEOUT_MILLIS = 30_000L

        /** Creates an [HttpClient] configured for the hub: JSON and short timeouts suited to a LAN. */
        public fun createHttpClient(): HttpClient = HttpClient {
            expectSuccess = false
            install(ContentNegotiation) { json(FieldnoteJson) }
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
                requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
            }
        }
    }
}
