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
            "454 4.7.0 Temporary authentication failure",
            "454 4.7.0 Cannot authenticate due to temporary system problem",
            "421 4.7.0 Try again later, closing connection",
            "451-4.3.0 Internal server problem",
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
            "535 5.7.8 Error: authentication failed: (reason unavailable)",
            "535-5.7.8 Username and Password not accepted.",
            "534 5.7.9 Application-specific password required",
            "Unknown user 454",
        ).forEach { assertFalse(it, refusedForNow(it)) }
    }
}
