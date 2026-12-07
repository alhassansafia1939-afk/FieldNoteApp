package dev.fieldnote.engine.sync

/**
 * The content of the team QR code: `http://<lan-ip>:<port>/pair?token=<one-time-token>`.
 *
 * Parsing is shared so the phone accepts exactly what the laptop produces, whether scanned or typed.
 */
public data class PairingLink(
    val baseUrl: String,
    val token: String,
) {
    /** The full link encoded in the QR code. */
    override fun toString(): String = "$baseUrl${SyncApi.PAIR_LINK_PATH}?${SyncApi.TOKEN_PARAMETER}=$token"

    public companion object {
        private val pattern = Regex("""^(https?://[^/\s?#]+)/pair\?(?:.*&)?token=([A-Za-z0-9_-]+)(?:&.*)?$""")

        /** Parses a scanned or typed link, tolerating surrounding spaces and a missing `http://`. */
        public fun parse(text: String): PairingLink? {
            val trimmed = text.trim()
            val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "http://$trimmed"
            }
            val match = pattern.matchEntire(withScheme) ?: return null
            return PairingLink(match.groupValues[1], match.groupValues[2])
        }
    }
}
