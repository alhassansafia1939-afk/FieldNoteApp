package dev.fieldnote.engine

import kotlin.uuid.Uuid

/** Creates identifiers. Uses random UUIDs so ids created offline on different devices never clash. */
public object Ids {
    /** A new random UUID string. */
    public fun newId(): String = Uuid.random().toString()

    /** A short random token for pairing and device authentication. */
    public fun newToken(): String = Uuid.random().toHexString()
}
