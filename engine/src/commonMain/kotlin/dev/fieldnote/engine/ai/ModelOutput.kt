package dev.fieldnote.engine.ai

import kotlinx.serialization.json.Json

/** Extracts and decodes JSON from model replies, which often wrap it in prose or code fences. */
internal object ModelOutput {
    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    /** Returns the outermost JSON object in [reply], or `null` if there is none. */
    fun extractObject(reply: String): String? {
        val start = reply.indexOf('{')
        val end = reply.lastIndexOf('}')
        return if (start in 0 until end) reply.substring(start, end + 1) else null
    }
}
