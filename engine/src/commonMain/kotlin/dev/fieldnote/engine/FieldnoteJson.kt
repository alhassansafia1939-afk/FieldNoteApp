package dev.fieldnote.engine

import kotlinx.serialization.json.Json

/**
 * The JSON configuration shared by every Fieldnote component, so a survey or response
 * written on one platform is read identically on every other.
 */
public val FieldnoteJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = false
    explicitNulls = false
    prettyPrint = false
}
