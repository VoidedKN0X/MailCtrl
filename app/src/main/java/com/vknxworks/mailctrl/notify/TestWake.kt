package com.vknxworks.mailctrl.notify

import java.net.HttpURLConnection
import java.net.URL

/** "Send a test wake-up": posts to your own push address only, exactly as your mail watcher will. */
object TestWake {
    sealed interface Result {
        data object Sent : Result

        data object Failed : Result

        /** The address answered with another one. It isn't followed: that could lead anywhere. */
        data class SentOn(val host: String) : Result
    }

    fun post(address: String): Result = runCatching {
        val conn = URL(address).openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 15_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "text/plain")
            conn.outputStream.use { it.write("MailCtrl test".toByteArray()) }
            when (conn.responseCode) {
                in 200..299 -> Result.Sent
                in 300..399 -> URL(URL(address), conn.getHeaderField("Location")).host.takeIf { it.isNotEmpty() }?.let { Result.SentOn(it) } ?: Result.Failed
                else -> Result.Failed
            }
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(Result.Failed)
}
