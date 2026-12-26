package com.vknxworks.mailctrl.notify

import com.vknxworks.mailctrl.mail.SignIns
import org.junit.Assert.assertEquals
import org.junit.Test

class RefusedNoticeTest {
    private var refused = emptySet<String>()
    private var told = emptySet<String>()
    private val shown = mutableListOf<String>()
    private val gone = mutableListOf<String>()
    private var allowed = true

    /** A new process, with what was kept. */
    private fun notice() = RefusedNotice({ refused }, { told }, { told = it }, { gone += it })

    private fun signIns(n: RefusedNotice) = SignIns({ refused }, { refused = it; n.changed(it) })

    private fun check(id: String) = notice().tell(id) { allowed.also { if (it) shown += id } }

    @Test
    fun oneNoticeForOneRefusal() {
        check("a")
        assertEquals(emptyList<String>(), shown)
        signIns(notice()).of("a").refused()
        check("a"); check("a"); check("b")
        assertEquals(listOf("a"), shown)
    }

    @Test
    fun goesWithAnotherSignInAndSpeaksAgainWhenThatIsRefusedToo() {
        val s = signIns(notice())
        s.of("a").refused(); s.of("b").refused()
        check("a"); check("b")
        s.savedAnew("a")
        assertEquals(listOf("a"), gone)
        check("a")
        assertEquals(listOf("a", "b"), shown)
        s.of("a").refused()
        check("a"); check("b")
        assertEquals(listOf("a", "b", "a"), shown)
    }

    @Test
    fun notAllowedIsTriedAgain() {
        allowed = false
        signIns(notice()).of("a").refused()
        check("a")
        allowed = true
        check("a"); check("a")
        assertEquals(listOf("a"), shown)
    }
}
