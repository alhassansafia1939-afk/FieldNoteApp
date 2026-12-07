package dev.fieldnote.data.hub

import kotlin.time.Instant

/** A survey as listed on the laptop. */
public data class HubSurveySummary(
    val id: String,
    val title: String,
    val publishedVersion: Int?,
    val updatedAt: Instant,
)

/** A phone paired with the laptop. */
public data class Device(
    val id: String,
    val deviceName: String,
    val enumeratorName: String,
    val pairedAt: Instant,
    val lastSyncAt: Instant?,
    val revoked: Boolean,
)

/** The outcome of publishing a survey. */
public sealed interface PublishResult {
    /** Published as [version]. */
    public data class Published(val version: Int) : PublishResult

    /** Not published because of design errors. */
    public data class Invalid(val errors: List<String>) : PublishResult

    /** No survey with that id. */
    public data object NotFound : PublishResult
}
