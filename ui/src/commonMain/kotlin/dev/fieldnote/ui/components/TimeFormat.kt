package dev.fieldnote.ui.components

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Human-friendly times, in the device's time zone. */
public object TimeFormat {
    private val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    /** "4 Dec, 14:05". */
    public fun dateTime(instant: Instant, zone: TimeZone = TimeZone.currentSystemDefault()): String {
        val local = instant.toLocalDateTime(zone)
        val minute = local.minute.toString().padStart(2, '0')
        return "${local.day} ${months[local.month.ordinal]}, ${local.hour}:$minute"
    }

    /** "4 Dec". */
    public fun date(instant: Instant, zone: TimeZone = TimeZone.currentSystemDefault()): String {
        val local = instant.toLocalDateTime(zone)
        return "${local.day} ${months[local.month.ordinal]}"
    }

    /** "4 Dec" for a calendar day. */
    public fun dayLabel(day: LocalDate): String = "${day.day} ${months[day.month.ordinal]}"

    /** "just now", "5 min ago", "3 h ago", or a date for anything older than a day. */
    public fun relative(instant: Instant, now: Instant): String {
        val elapsed = now - instant
        return when {
            elapsed < 1.minutes -> "just now"
            elapsed < 1.hours -> "${elapsed.inWholeMinutes} min ago"
            elapsed < 1.days -> "${elapsed.inWholeHours} h ago"
            else -> dateTime(instant)
        }
    }
}
