package dev.fieldnote.engine.model

import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A respondent's answer to one question. */
@Serializable
public sealed interface Answer {
    /** A free-text answer. */
    @Serializable
    @SerialName("text")
    public data class Text(val value: String) : Answer

    /** A whole-number answer. */
    @Serializable
    @SerialName("integer")
    public data class Whole(val value: Long) : Answer

    /** A decimal answer. */
    @Serializable
    @SerialName("decimal")
    public data class Decimal(val value: Double) : Answer

    /** The code of a single selected choice (also used for yes/no and consent). */
    @Serializable
    @SerialName("choice")
    public data class Selected(val code: String) : Answer

    /** The codes of all selected choices, in choice order. */
    @Serializable
    @SerialName("choices")
    public data class MultiSelected(val codes: List<String>) : Answer

    /** A calendar date. */
    @Serializable
    @SerialName("date")
    public data class Day(val value: LocalDate) : Answer
}

/** Returns true when the answer carries no information (blank text or nothing selected). */
public fun Answer.isBlank(): Boolean = when (this) {
    is Answer.Text -> value.isBlank()
    is Answer.MultiSelected -> codes.isEmpty()
    else -> false
}
