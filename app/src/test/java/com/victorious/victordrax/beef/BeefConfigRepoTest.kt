package com.victorious.victordrax.beef

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * One method on purpose: the preferences DataStore delegate is a process-wide singleton, so a
 * second test method would open the same file twice under Robolectric.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BeefConfigRepoTest {
    @Test fun passwordIsEncryptedAndLegacyPlaintextIsRewritten() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val key = BeefPasswordCipher.newKey()
        val repo = BeefConfigRepo(ctx) { key }

        assertTrue(repo.save(BeefConfig(host = "127.0.0.1", port = 3000, username = "beef", password = "s3cret-beef")))
        assertEquals("s3cret-beef", repo.current().password)
        val sealed = datastoreText(ctx)
        assertTrue(sealed.contains(BeefPasswordCipher.PREFIX))
        assertFalse(sealed.contains("s3cret-beef"))
        assertFalse(repo.current().toString().contains("s3cret-beef"))

        ctx.beefDataStore.edit { it[stringPreferencesKey("password")] = "s3cret-beef" }
        repo.migrateLegacyPassword()
        val migrated = datastoreText(ctx)
        assertFalse(migrated.contains("s3cret-beef"))
        assertTrue(migrated.contains(BeefPasswordCipher.PREFIX))
        assertEquals("s3cret-beef", repo.current().password)

        val blocked = BeefConfigRepo(ctx) { error("keystore unavailable") }
        assertFalse(blocked.save(BeefConfig(password = "s3cret-beef")))
        assertFalse(datastoreText(ctx).contains("s3cret-beef"))
        assertEquals("", blocked.current().password)
    }

    private fun datastoreText(ctx: Context): String {
        val direct = File(ctx.filesDir, "datastore/beef_settings.preferences_pb")
        assertTrue("missing ${direct.absolutePath}", direct.exists())
        return direct.readText(Charsets.ISO_8859_1)
    }
}
