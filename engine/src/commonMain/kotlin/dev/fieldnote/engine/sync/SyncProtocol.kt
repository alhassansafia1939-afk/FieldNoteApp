package dev.fieldnote.engine.sync

import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.record.ResponseRecord
import kotlinx.serialization.Serializable

/**
 * The HTTP contract between phones, browsers and the laptop hub, shared by client and server
 * so both sides always agree on paths and payloads.
 */
public object SyncApi {
    /** Pairs a phone using a one-time token from the QR code. */
    public const val PAIR: String = "/api/pair"

    /** Lists the published surveys (needs a device token). */
    public const val SURVEYS: String = "/api/surveys"

    /** Uploads a batch of responses (needs a device token). */
    public const val RESPONSES: String = "/api/responses"

    /** The survey currently open for self-fill. */
    public const val SELF_FILL_SURVEY: String = "/api/self-fill/survey"

    /** Submits a self-filled response. */
    public const val SELF_FILL_RESPONSES: String = "/api/self-fill/responses"

    /** Health check used to tell "laptop unreachable" from other errors. */
    public const val PING: String = "/api/ping"

    /** Path of the pairing link encoded in the team QR code. */
    public const val PAIR_LINK_PATH: String = "/pair"

    /** Query parameter of the pairing link that carries the one-time token. */
    public const val TOKEN_PARAMETER: String = "token"

    /** Header carrying the device token, as `Bearer <token>`. */
    public const val AUTHORIZATION: String = "Authorization"

    /** Largest batch a client may upload at once. */
    public const val MAX_BATCH_SIZE: Int = 50
}

/** Sent by a phone to pair with the hub. */
@Serializable
public data class PairRequest(
    val pairingToken: String,
    val deviceName: String,
    val enumeratorName: String,
)

/** The hub's answer to a successful [PairRequest]. */
@Serializable
public data class PairResponse(
    val deviceId: String,
    val deviceToken: String,
    val hubName: String,
)

/** The published surveys a paired device should have. */
@Serializable
public data class SurveyList(val surveys: List<Survey>)

/** A batch of at most [SyncApi.MAX_BATCH_SIZE] responses. */
@Serializable
public data class UploadBatch(val records: List<ResponseRecord>)

/**
 * The hub's answer to an [UploadBatch].
 *
 * @property accepted ids now stored on the hub, including ids it already had.
 * @property rejected ids refused, with reasons; the client keeps them for a later retry.
 */
@Serializable
public data class UploadResult(
    val accepted: List<String>,
    val rejected: List<Rejection> = emptyList(),
)

/** Why a record was refused. */
@Serializable
public data class Rejection(
    val id: String,
    val reason: String,
)

/** A self-filled response submitted from a browser. */
@Serializable
public data class SelfFillSubmission(val record: ResponseRecord)

/** A human-readable error returned by the hub. */
@Serializable
public data class ApiError(val message: String)
