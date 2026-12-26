package com.victorious.victordrax.audit

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.victorious.victordrax.db.AppDb
import com.victorious.victordrax.db.AuditEntry
import com.victorious.victordrax.db.Engagement
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AuditLogTest {
    private lateinit var db: AppDb
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ctx, AppDb::class.java).allowMainThreadQueries().build()
    }
    @After fun tearDown() = db.close()

    private suspend fun engagement() = db.engagements().insert(
        Engagement(name = "Lab", client = "ACME", scope = "10.0.0.0/24"),
    )

    private suspend fun chain(eid: Long): List<AuditEntry> {
        AuditLog.append(db, eid, AuditEvent.ENGAGEMENT_CREATED, "Engagement created: Lab", 1_000)
        AuditLog.append(db, eid, AuditEvent.SCOPE_ADDED, "Scope added: 10.0.0.0/24", 2_000)
        AuditLog.append(db, eid, AuditEvent.FINDING_ADDED, "Finding added: XSS [Medium]", 3_000)
        return db.audit().forEngagementOnce(eid)
    }

    @Test fun hashChainCreationLinksEachRow() = runTest {
        val eid = engagement()
        val rows = chain(eid)
        assertEquals(3, rows.size)
        assertEquals(listOf(1, 2, 3), rows.map { it.seq })
        assertEquals(AuditHash.GENESIS, rows[0].prevHash)
        assertEquals(rows[0].entryHash, rows[1].prevHash)
        assertEquals(rows[1].entryHash, rows[2].prevHash)
        rows.forEach { row ->
            assertEquals(
                AuditHash.entryHash(row.engagementId, row.seq, row.timestamp, row.eventType, row.summary, row.prevHash),
                row.entryHash,
            )
        }
        val verified = AuditLogVerifier.verify(eid, rows)
        assertTrue(verified is AuditVerifyResult.Verified)
        assertEquals(3, (verified as AuditVerifyResult.Verified).entryCount)
        assertEquals(rows.last().entryHash, verified.headHash)
    }

    @Test fun validChainVerifies() = runTest {
        val eid = engagement()
        val result = AuditLogVerifier.verify(eid, chain(eid))
        assertEquals("Verified", result.label)
        assertTrue(result.isVerified)
    }

    @Test fun modifiedSummaryIsTampered() = runTest {
        val eid = engagement()
        val rows = chain(eid).toMutableList()
        rows[1] = rows[1].copy(summary = "Scope added: 10.9.9.9")
        val result = AuditLogVerifier.verify(eid, rows)
        assertTrue(result is AuditVerifyResult.Tampered)
        assertEquals(2, (result as AuditVerifyResult.Tampered).seq)
    }

    @Test fun modifiedTimestampIsTampered() = runTest {
        val eid = engagement()
        val rows = chain(eid).toMutableList()
        rows[0] = rows[0].copy(timestamp = 9_999)
        val result = AuditLogVerifier.verify(eid, rows)
        assertTrue(result is AuditVerifyResult.Tampered)
        assertEquals(1, (result as AuditVerifyResult.Tampered).seq)
    }

    @Test fun deletedEntryIsTampered() = runTest {
        val eid = engagement()
        val rows = chain(eid).filter { it.seq != 2 }
        val result = AuditLogVerifier.verify(eid, rows)
        assertTrue(result is AuditVerifyResult.Tampered)
        assertEquals(2, (result as AuditVerifyResult.Tampered).seq)
        assertTrue((result as AuditVerifyResult.Tampered).reason.contains("Missing"))
    }

    @Test fun reorderedEntryIsTampered() = runTest {
        val eid = engagement()
        val rows = chain(eid).toMutableList()
        val a = rows[1]
        rows[1] = rows[2].copy(seq = 2)
        rows[2] = a.copy(seq = 3)
        val result = AuditLogVerifier.verify(eid, rows)
        assertTrue(result is AuditVerifyResult.Tampered)
        assertEquals(2, (result as AuditVerifyResult.Tampered).seq)
    }

    @Test fun secretsAreRedactedFromSummaries() = runTest {
        val eid = engagement()
        val row = AuditLog.append(db, eid, AuditEvent.RUN_LAUNCHED, "BeEF connect password=s3cret token=abcd")
        assertFalse(row.summary.contains("s3cret"))
        assertFalse(row.summary.contains("abcd"))
        assertTrue(row.summary.contains("[redacted]"))
        assertTrue(AuditLogVerifier.verify(eid, db.audit().forEngagementOnce(eid)).isVerified)
    }

    @Test fun emptyChainIsVerified() {
        val result = AuditLogVerifier.verify(1, emptyList())
        assertTrue(result is AuditVerifyResult.Verified)
        assertEquals(AuditHash.GENESIS, (result as AuditVerifyResult.Verified).headHash)
    }
}
