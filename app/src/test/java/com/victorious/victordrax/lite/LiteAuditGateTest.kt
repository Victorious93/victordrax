package com.victorious.victordrax.lite

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.victorious.victordrax.audit.AuditEvent
import com.victorious.victordrax.audit.AuditLogVerifier
import com.victorious.victordrax.db.AppDb
import com.victorious.victordrax.db.Engagement
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiteAuditGateTest {
    private lateinit var db: AppDb
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ctx, AppDb::class.java).allowMainThreadQueries().build()
    }

    @After fun tearDown() = db.close()

    private suspend fun authorized(): Engagement {
        val id = db.engagements().insert(
            Engagement(
                name = "Lab", client = "ACME", scope = "10.0.0.0/24\nlab.example",
                authorizedBy = "Jane Doe", authorizedDate = 1L, authDocUri = "content://sow.pdf",
                authorizationEndsAt = 9_000_000_000_000L,
            ),
        )
        return db.engagements().get(id)!!
    }

    @Test fun refusedAndLaunchedLiteRunsAreWrittenToTheAuditLog() = runTest {
        val engagement = authorized()
        val outOfScope = LiteRunGate.denial(engagement, "8.8.8.8")
        assertTrue(outOfScope!!.contains("outside"))
        LiteSession.refuse(db, engagement, "lite:tcp-connect", "8.8.8.8", outOfScope)

        val expired = engagement.copy(authorizationEndsAt = 1L)
        db.engagements().update(expired)
        val expiredReason = LiteRunGate.denial(db.engagements().get(engagement.id), "10.0.0.5", now = 5_000L)
        assertTrue(expiredReason!!.contains("expired"))
        LiteSession.refuse(db, expired, "lite:http-tls", "https://lab.example/", expiredReason)

        db.engagements().update(engagement)
        val live = db.engagements().get(engagement.id)!!
        assertEquals(null, LiteRunGate.denial(live, "10.0.0.5"))
        val runId = LiteSession.launch(db, live, "TCP Connect Port Scanner", "10.0.0.5", "tcp-connect 10.0.0.5")
        assertTrue(runId != null && runId > 0)

        val rows = db.audit().forEngagementOnce(engagement.id)
        assertEquals(3, rows.size)
        assertEquals(AuditEvent.RUN_REFUSED, rows[0].eventType)
        assertTrue(rows[0].summary.contains("8.8.8.8"))
        assertEquals(AuditEvent.RUN_REFUSED, rows[1].eventType)
        assertTrue(rows[1].summary.contains("expired"))
        assertEquals(AuditEvent.RUN_LAUNCHED, rows[2].eventType)
        assertTrue(rows[2].summary.contains("10.0.0.5"))
        assertTrue(AuditLogVerifier.verify(engagement.id, rows).isVerified)
    }
}
