package com.vknxworks.mailctrl.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarefulSettingsTest {
    private val dir: File = Files.createTempDirectory("settings").toFile()
    private val file = File(dir, "mailctrl.preferences_pb")

    @After fun clean() { dir.deleteRecursively() }

    /** One start of the app. */
    private fun start(block: suspend CoroutineScope.(SettingsRepository) -> Unit) = runBlocking {
        val job = Job()
        val scope = CoroutineScope(Dispatchers.IO + job)
        try {
            withTimeout(20_000) { block(SettingsRepository(PreferenceDataStoreFactory.create(scope = scope) { file }, file, scope)) }
        } finally {
            job.cancelAndJoin()
        }
    }

    /** What counts while they can't be read. A new setting has to be thought about here too. */
    private val careful = AppSettings(
        lockTimeout = LockTimeout.IMMEDIATELY,
        hideScreenshots = true,
        hideRecents = true,
        notifyEnabled = true,
        notifyInterval = 15,
        notificationContent = NotificationContent.NOTHING,
        pushEnabled = false,
        pushEndpoint = null,
        remoteContent = RemoteContent.ASK,
        markReadOnOpen = false,
        keepMessages = false,
        unifiedInbox = true,
        swipeRight = SwipeAction.NONE,
        swipeLeft = SwipeAction.NONE,
        confirmDelete = true,
        defaultAccount = "",
        pgpPassphrase = PassphraseMemory.NEVER,
        wkdLookup = false,
        darkMessages = true,
        suggestRecipients = false,
        conversations = true,
        undoSend = 10,
        encryptSubject = true,
        idle = false,
    )

    @Test fun `the first start has the usual settings`() = start { s ->
        s.loaded.first { it }
        assertTrue(s.real.value)
        assertEquals(AppSettings(), s.settings.value)
        assertEquals(AppSettings(), s.current())
        assertEquals(AppSettings(), s.currentIfReal())
    }

    @Test fun `what can't be read hides and asks, and is never changed`() {
        val mine = AppSettings(remoteContent = RemoteContent.ALWAYS, swipeLeft = SwipeAction.DELETE, idle = true, notifyEnabled = false, encryptSubject = false)
        start { it.update { mine } }
        val good = file.readBytes()
        for (bad in listOf(ByteArray(0), ByteArray(200) { 7 }, good.copyOf(good.size / 2))) {
            file.writeBytes(bad)
            start { s ->
                // Also before anything was read.
                assertEquals(careful, s.settings.value)
                assertFalse(s.real.value)
                s.loaded.first { it }
                assertFalse(s.real.value)
                assertEquals(careful, s.settings.value)
                assertEquals(careful, s.current())
                assertNull(s.currentIfReal())
                assertTrue(s.safe.notice.value)
                // Whoever starts, stops or removes something because of the settings waits.
                assertNull(withTimeoutOrNull(500) { s.stored.first() })
                assertTrue(runCatching { s.update { it.copy(idle = false) } }.exceptionOrNull() is SettingsUnreadableException)
                assertEquals(bad.toList(), file.readBytes().toList())
                // It was only for a moment.
                File(dir, "back").run { writeBytes(good); renameTo(file) }
                assertTrue(s.safe.tryAgain())
                s.real.first { it }
                assertEquals(mine, s.settings.value)
                assertEquals(mine, s.stored.first())
            }
        }
    }

    @Test fun `starting over has the usual settings and keeps the file`() {
        file.writeBytes(ByteArray(200) { 7 })
        start { s ->
            s.loaded.first { it }
            s.safe.startOver()
            s.real.first { it }
            assertEquals(AppSettings(), s.settings.value)
            s.update { it.copy(hideRecents = true) }
        }
        start { s -> assertTrue(s.current().hideRecents) }
        assertTrue(dir.list()!!.any { "unreadable" in it })
    }
}
