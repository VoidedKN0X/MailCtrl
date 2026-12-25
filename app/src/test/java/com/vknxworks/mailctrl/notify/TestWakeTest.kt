package com.vknxworks.mailctrl.notify

import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import org.junit.Assert.assertEquals
import org.junit.Test

/** "Send a test wake-up" goes to the push address itself and nowhere else. */
class TestWakeTest {
    @Test
    fun `another address is not followed`() {
        val got = mutableListOf<String>()
        val s = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        s.createContext("/") { x ->
            synchronized(got) { got += x.requestMethod + " " + x.requestURI + " " + String(x.requestBody.readBytes()) }
            val code = x.requestURI.path.drop(1).toIntOrNull() ?: 200
            if (x.requestURI.query != "nowhere" && code in 300..399) x.responseHeaders.add("Location", "http://localhost:${s.address.port}/200")
            x.sendResponseHeaders(code, -1)
            x.close()
        }
        s.start()
        try {
            fun post(path: String) = synchronized(got) { got.clear() }.let { TestWake.post("http://127.0.0.1:${s.address.port}/$path") }
            assertEquals(TestWake.Result.Sent, post("200"))
            assertEquals(listOf("POST /200 MailCtrl test"), got)
            for (code in listOf(301, 302, 303, 307, 308)) {
                assertEquals(TestWake.Result.SentOn("localhost"), post("$code"))
                assertEquals("$code", listOf("POST /$code MailCtrl test"), got)
            }
            assertEquals(TestWake.Result.Failed, post("302?nowhere"))
            assertEquals(TestWake.Result.Failed, post("404"))
        } finally {
            s.stop(0)
        }
        assertEquals(TestWake.Result.Failed, TestWake.post("http://127.0.0.1:${s.address.port}/200"))
        assertEquals(TestWake.Result.Failed, TestWake.post("not an address"))
    }
}
