package dev.fieldnote.data.sync

/** The outcome of a call to the laptop hub. */
public sealed interface ApiResult<out T> {
    /** The call succeeded. */
    public data class Success<T>(val value: T) : ApiResult<T>

    /** The call failed; [error] says why in words an enumerator can act on. */
    public data class Failure(val error: SyncError) : ApiResult<Nothing>
}

/** Why talking to the laptop failed. Each message tells the user what to do next. */
public sealed class SyncError(public val message: String) {
    /** The laptop could not be reached at all. */
    public data object Unreachable :
        SyncError("Laptop not reachable: are you on its Wi-Fi, and is Fieldnote open on the laptop?")

    /** The phone's token is unknown or was revoked by the researcher. */
    public data object NotAuthorized :
        SyncError("This phone is no longer paired with the laptop. Ask the researcher for a new pairing QR code.")

    /** The pairing code was already used or has expired. */
    public data object PairingCodeInvalid :
        SyncError("This pairing code was already used or has expired. Ask the researcher to show a new QR code.")

    /** The phone is not paired yet. */
    public data object NotPaired : SyncError("Pair this phone with the laptop first.")

    /** The laptop answered with an error. */
    public class Server(message: String) : SyncError(message)

    override fun toString(): String = message
}
