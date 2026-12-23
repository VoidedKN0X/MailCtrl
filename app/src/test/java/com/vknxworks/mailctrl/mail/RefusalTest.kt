package com.vknxworks.mailctrl.mail

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefusalTest {
    @Test
    fun `a passing refusal is not a wrong password`() {
        listOf(
            "[ALERT] Too many simultaneous connections. (Failure)",
            "[LIMIT] Maximum number of connections from user+IP exceeded (mail_max_userip_connections=10)",
            "Maximum number of connections from user+IP exceeded (mail_max_userip_connections=10)",
            "[UNAVAILABLE] Temporary authentication failure.",
            "[INUSE] Mailbox in use",
            "Too many login attempts, please try again later",
        ).forEach { assertTrue(it, refusedForNow(it)) }
    }

    @Test
    fun `a wrong password stays one`() {
        listOf(
            "",
            "[AUTHENTICATIONFAILED] Authentication failed.",
            "[AUTHENTICATIONFAILED] Invalid credentials (Failure)",
            "[ALERT] Application-specific password required: https://example.org (Failure)",
            "[WEBALERT https://example.org] Web login required.",
            "[AUTHENTICATIONFAILED] Too many failed attempts",
            "LOGIN failed.",
        ).forEach { assertFalse(it, refusedForNow(it)) }
    }
}
