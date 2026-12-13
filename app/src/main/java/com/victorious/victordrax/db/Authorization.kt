package com.victorious.victordrax.db

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Authorization window for an engagement.
 *
 * [Engagement.authorizationEndsAt] is exclusive: a run may start while `now` is strictly before it.
 * A null end date is a legacy row and blocks runs until the operator sets one. The end date changes
 * only through [validateGrant], the same step that records who authorized the window and when.
 */
object Authorization {
    enum class Status { INCOMPLETE, NEEDS_END_DATE, ACTIVE, EXPIRED }

    fun status(e: Engagement, now: Long): Status {
        val end = e.authorizationEndsAt
        return when {
            !e.isAuthorized -> Status.INCOMPLETE
            end == null || end <= 0L -> Status.NEEDS_END_DATE
            now >= end -> Status.EXPIRED
            else -> Status.ACTIVE
        }
    }

    fun menuSuffix(e: Engagement, now: Long = System.currentTimeMillis()): String = when (status(e, now)) {
        Status.INCOMPLETE -> " (no authorization)"
        Status.NEEDS_END_DATE -> " (end date required)"
        Status.EXPIRED -> " (expired)"
        Status.ACTIVE -> ""
    }

    /** Why the window itself refuses a run, or null when the end date is still ahead. */
    fun endDateBlock(endsAt: Long?, now: Long, zone: TimeZone = TimeZone.getDefault()): String? = when {
        endsAt == null || endsAt <= 0L ->
            "This engagement has no authorization end date. Set one before running tools or workflows."
        now >= endsAt ->
            "Authorization expired on ${formatInclusiveEnd(endsAt, zone)}. Re-authorize with a new end date before running tools or workflows."
        else -> null
    }

    /** Why a tool or workflow run must be refused, or null when it may start. */
    fun denial(
        e: Engagement,
        unauthorizedMessage: String,
        now: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.getDefault(),
    ): String? = if (!e.isAuthorized) unauthorizedMessage else endDateBlock(e.authorizationEndsAt, now, zone)

    /**
     * Checks the explicit authorize / re-authorize step.
     * [endsAtExclusive] is the instant the window closes. Returns an error, or null when the grant may be saved.
     */
    fun validateGrant(who: String, authorizedDate: Long, docUri: String, endsAtExclusive: Long?, now: Long): String? = when {
        who.isBlank() -> "Enter who authorized this engagement."
        authorizedDate <= 0L -> "Set the authorization date."
        docUri.isBlank() -> "Attach the signed authorization document."
        endsAtExclusive == null || endsAtExclusive <= 0L ->
            "Set an authorization end date. It is required before tools or workflows can run."
        endsAtExclusive <= authorizedDate -> "The end date must be after the authorization date."
        endsAtExclusive <= now -> "The end date must be in the future."
        else -> null
    }

    /** When the operator did not pick a date, record the moment they confirmed the step. */
    fun recordedWhen(dateTouched: Boolean, pickedDate: Long, now: Long): Long =
        if (dateTouched && pickedDate > 0L) pickedDate else now

    /**
     * Material date pickers return UTC midnight of the selected civil day.
     * The window closes at the next local midnight, so that day is included.
     */
    fun exclusiveEndOfPickedDay(pickerUtcMillis: Long, zone: TimeZone = TimeZone.getDefault()): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        utc.timeInMillis = pickerUtcMillis
        val local = Calendar.getInstance(zone)
        local.clear()
        local.set(Calendar.YEAR, utc.get(Calendar.YEAR))
        local.set(Calendar.MONTH, utc.get(Calendar.MONTH))
        local.set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH))
        local.set(Calendar.HOUR_OF_DAY, 0)
        local.set(Calendar.MINUTE, 0)
        local.set(Calendar.SECOND, 0)
        local.set(Calendar.MILLISECOND, 0)
        local.add(Calendar.DAY_OF_MONTH, 1)
        return local.timeInMillis
    }

    /** UTC midnight of the inclusive end day, for putting a stored window back into a date picker. */
    fun pickedDayForExclusiveEnd(exclusiveEnd: Long, zone: TimeZone = TimeZone.getDefault()): Long {
        val local = Calendar.getInstance(zone)
        local.timeInMillis = exclusiveEnd - 1
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        utc.clear()
        utc.set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        utc.set(Calendar.MILLISECOND, 0)
        return utc.timeInMillis
    }

    fun formatDay(ms: Long, zone: TimeZone): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = zone }.format(Date(ms))

    fun formatInclusiveEnd(exclusiveEnd: Long, zone: TimeZone = TimeZone.getDefault()): String =
        formatDay(exclusiveEnd - 1, zone)

    fun endDateLabel(endsAt: Long?, zone: TimeZone = TimeZone.getDefault()): String =
        if (endsAt == null || endsAt <= 0L) "not set" else formatInclusiveEnd(endsAt, zone)
}
