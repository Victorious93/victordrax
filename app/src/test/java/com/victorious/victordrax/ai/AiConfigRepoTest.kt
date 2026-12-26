package com.victorious.victordrax.ai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AiConfigRepoTest {
    @Test fun apiKeyIsEncryptedAtRestAndNotLeftInPlaintext() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val key = AiKeyCipher.newKey()
        val repo = AiConfigRepo(ctx) { key }
        val cfg = AiEndpointConfig(
            enabled = true,
            endpointUrl = "http://127.0.0.1:11434/v1/chat/completions",
            model = "lab-model",
            apiKey = "lab-secret-key",
        )
        assertTrue(repo.save(cfg))
        assertEquals("lab-secret-key", repo.current().apiKey)
        val stored = datastoreText(ctx)
        assertTrue(stored.contains(AiKeyCipher.PREFIX))
        assertFalse(stored.contains("lab-secret-key"))
        assertFalse(repo.current().toString().contains("lab-secret-key"))

        val blocked = AiConfigRepo(ctx) { error("keystore unavailable") }
        assertFalse(blocked.save(cfg))
        assertFalse(datastoreText(ctx).contains("lab-secret-key"))
    }

    private fun datastoreText(ctx: Context): String {
        val direct = File(ctx.filesDir, "datastore/ai_settings.preferences_pb")
        assertTrue("missing ${direct.absolutePath}", direct.exists())
        return direct.readText(Charsets.ISO_8859_1)
    }
}
