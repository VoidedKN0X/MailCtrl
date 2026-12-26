package com.vknxworks.mailctrl.mail

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class SignInsTest {
    private class No : Exception()

    private var kept = emptySet<String>()
    private var accepted = ""
    private val sent = AtomicInteger()
    private var answer: () -> String = { throw No() }

    private fun signIns() = SignIns({ kept }, { kept = it }).also { it.onAccepted = { id -> accepted += id } }

    private suspend fun ask(s: SignIns.SignIn, writes: Boolean = false): String =
        runCatching { s.send({ No() }, { it is No }, writes) { sent.incrementAndGet(); yield(); answer() } }.getOrElse { it.javaClass.simpleName }

    @Test fun aRefusedSignInIsNotSentAgain() = runBlocking {
        val all = signIns()
        val s = all.of("a")
        repeat(5) { assertEquals("No", ask(s)) }
        assertEquals(1, sent.get())
        // Nor by another client, or by the background check in a process of its own.
        assertEquals("No", ask(all.of("a")))
        assertEquals("No", ask(signIns().of("a")))
        assertEquals(1, sent.get())
        // Another server isn't concerned.
        answer = { "ok" }
        assertEquals("ok", ask(all.of("b")))
    }

    @Test fun retryAsksOnceAndTheOthersWaitForIt() = runBlocking {
        val all = signIns()
        val s = all.of("a")
        ask(s)
        all.tryAgain("a")
        assertEquals(List(4) { "No" }, List(4) { async(Dispatchers.Default) { ask(s) } }.awaitAll())
        assertEquals(2, sent.get())
        all.tryAgain("a")
        answer = { "ok" }
        assertEquals(List(4) { "ok" }, List(4) { async(Dispatchers.Default) { ask(s) } }.awaitAll())
        assertEquals("a", accepted)
        assertEquals(emptySet<String>(), kept)
        assertFalse(s.isRefused)
    }

    @Test fun aNewStartAsksOnce() = runBlocking {
        ask(signIns().of("a"))
        val all = signIns()
        all.newStart()
        repeat(3) { ask(all.of("a")) }
        assertEquals(2, sent.get())
    }

    @Test fun aChangeIsNeverTheOneThatAsksAgain() = runBlocking {
        val all = signIns()
        val s = all.of("a")
        ask(s)
        all.tryAgain("a")
        assertEquals("No", ask(s, writes = true))
        assertEquals(1, sent.get())
        answer = { "ok" }
        assertEquals("ok", ask(s))
        assertEquals("ok", ask(s, writes = true))
    }

    @Test fun noAnswerKeepsTheTry() = runBlocking {
        val all = signIns()
        val s = all.of("a")
        ask(s)
        all.tryAgain("a")
        answer = { throw IOException() }
        assertEquals("IOException", ask(s))
        assertTrue("a" in kept)
        answer = { "ok" }
        assertEquals("ok", ask(s))
        assertEquals(3, sent.get())
    }

    @Test fun aSignInSavedAnewIsSent() = runBlocking {
        val all = signIns()
        val old = all.of("a")
        ask(old)
        all.savedAnew("a")
        assertEquals(emptySet<String>(), kept)
        // A late refusal of the old one doesn't count for the new one.
        ask(old)
        answer = { "ok" }
        assertEquals("ok", ask(all.of("a")))
        assertEquals(emptySet<String>(), kept)
    }

    @Test fun leavingThePageDoesNotLoseTheAnswer() = runBlocking {
        val all = signIns()
        val s = all.of("a")
        ask(s)
        all.tryAgain("a")
        val started = CompletableDeferred<Unit>()
        val go = CompletableDeferred<Unit>()
        val job = launch(Dispatchers.Default) { s.send({ No() }, { it is No }) { started.complete(Unit); go.await(); "ok" } }
        started.await()
        job.cancel()
        go.complete(Unit)
        job.join()
        assertEquals("a", accepted)
        assertFalse(s.isRefused)
    }
}
