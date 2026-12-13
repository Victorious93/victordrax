package com.victorious.victordrax

import com.victorious.victordrax.db.Authorization
import com.victorious.victordrax.db.Engagement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class AuthorizationTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val base = Engagement(
        id = 1, name = "Lab", client = "Me", scope = "10.0.0.0/24",
        authorizedBy = "Ann", authorizedDate = 1_000L, authDocUri = "content://doc",
    )

    private fun utcMidnight(year: Int, month: Int, day: Int): Long {
        val cal = Calendar.getInstance(utc)
        cal.clear()
        cal.set(year, month, day, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    @Test fun missingEndDateBlocksRuns() {
        val msg = Authorization.endDateBlock(null, 5_000L, utc)
        assertTrue(msg!!.contains("end date"))
        assertEquals(Authorization.Status.NEEDS_END_DATE, Authorization.status(base, 5_000L))
        assertTrue(Authorization.denial(base, "no record", 5_000L, utc)!!.contains("end date"))
    }

    @Test fun unauthorizedMessageWinsOverMissingEndDate() {
        val open = base.copy(authDocUri = "")
        assertEquals("no record", Authorization.denial(open, "no record", 5_000L, utc))
        assertEquals(Authorization.Status.INCOMPLETE, Authorization.status(open, 5_000L))
        assertEquals(" (no authorization)", Authorization.menuSuffix(open, 5_000L))
    }

    @Test fun activeWindowAllowsRunsUntilExclusiveEnd() {
        val picked = utcMidnight(2026, Calendar.DECEMBER, 13)
        val end = Authorization.exclusiveEndOfPickedDay(picked, utc)
        assertEquals(picked + 86_400_000L, end)
        val live = base.copy(authorizationEndsAt = end)
        assertNull(Authorization.endDateBlock(end, end - 1, utc))
        assertEquals(Authorization.Status.ACTIVE, Authorization.status(live, end - 1))
        assertEquals("", Authorization.menuSuffix(live, end - 1))
        val expired = Authorization.endDateBlock(end, end, utc)
        assertTrue(expired!!.contains("expired", ignoreCase = true))
        assertTrue(expired.contains("2026-12-13"))
        assertEquals(Authorization.Status.EXPIRED, Authorization.status(live, end))
        assertEquals(" (expired)", Authorization.menuSuffix(live, end))
        assertEquals("2026-12-13", Authorization.endDateLabel(end, utc))
        assertEquals("not set", Authorization.endDateLabel(null, utc))
    }

    @Test fun pickedDaySurvivesAZoneWestOfUtc() {
        val ny = TimeZone.getTimeZone("America/New_York")
        val picked = utcMidnight(2026, Calendar.JULY, 1)
        val end = Authorization.exclusiveEndOfPickedDay(picked, ny)
        assertEquals("2026-07-01", Authorization.formatInclusiveEnd(end, ny))
        assertEquals(picked, Authorization.pickedDayForExclusiveEnd(end, ny))
        assertTrue(end > picked)
        assertNull(Authorization.endDateBlock(end, end - 1, ny))
        assertTrue(Authorization.endDateBlock(end, end, ny)!!.contains("2026-07-01"))
    }

    @Test fun grantRequiresWhoWhenDocumentAndFutureEnd() {
        val now = 1_000_000L
        val end = now + 10_000L
        assertNull(Authorization.validateGrant("Ann", now - 5, "content://d", end, now))
        assertEquals("Enter who authorized this engagement.", Authorization.validateGrant("  ", now, "content://d", end, now))
        assertEquals("Attach the signed authorization document.", Authorization.validateGrant("Ann", now, "", end, now))
        assertTrue(Authorization.validateGrant("Ann", now, "content://d", null, now)!!.contains("end date"))
        assertEquals("The end date must be after the authorization date.", Authorization.validateGrant("Ann", end, "content://d", end, now))
        assertEquals("The end date must be in the future.", Authorization.validateGrant("Ann", now - 5, "content://d", now, now))
    }

    @Test fun reauthorizationRecordsNowWhenTheDateWasNotPicked() {
        assertEquals(50L, Authorization.recordedWhen(dateTouched = true, pickedDate = 50L, now = 99L))
        assertEquals(99L, Authorization.recordedWhen(dateTouched = false, pickedDate = 50L, now = 99L))
        assertEquals(99L, Authorization.recordedWhen(dateTouched = true, pickedDate = 0L, now = 99L))
    }
}
