package com.vknxworks.mailctrl.mail

import java.net.Inet6Address
import java.net.InetAddress

/**
 * Which server addresses can only be on your own network. Security "None" is accepted for these alone when an
 * account is added: over the internet it would send the password and every message in the clear.
 *
 * Private are: this phone itself (127.0.0.0/8, ::1, localhost), private and link-local IPv4 (10/8, 172.16/12,
 * 192.168/16, 169.254/16), the carrier-grade NAT range 100.64/10 that Tailscale uses, unique-local and
 * link-local IPv6 (fc00::/7, fe80::/10), names without a dot (nas) and names ending in .lan, .local,
 * .home, .home.arpa, .internal, .localdomain, .fritz.box or Tailscale's .ts.net. No name is looked up here.
 */
object PrivateHosts {
    private val LOCAL_SUFFIXES = listOf(".lan", ".local", ".home", ".home.arpa", ".internal", ".localdomain", ".fritz.box", ".ts.net", ".localhost")
    private val IPV4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

    fun isPrivateHost(host: String): Boolean {
        val h = host.lowercase().trim().trim('[', ']').trimEnd('.')
        if (h.isEmpty()) return false
        ipLiteral(h)?.let { return isPrivateAddress(it) }
        // Digits and dots that aren't a valid IPv4 address (1.2.3, 999.1.1.1) are nobody's private name.
        if (h.all { it.isDigit() || it == '.' }) return false
        if (!h.contains('.')) return true
        return LOCAL_SUFFIXES.any { h.endsWith(it) }
    }

    fun isPrivateAddress(addr: InetAddress): Boolean {
        if (addr.isLoopbackAddress) return true
        val b = addr.address
        if (addr is Inet6Address) {
            val first = b[0].toInt() and 0xFF
            val second = b[1].toInt() and 0xFF
            return (first and 0xFE) == 0xFC || (first == 0xFE && (second and 0xC0) == 0x80)
        }
        if (b.size != 4) return false
        val a0 = b[0].toInt() and 0xFF
        val a1 = b[1].toInt() and 0xFF
        return a0 == 10 ||
            (a0 == 172 && a1 in 16..31) ||
            (a0 == 192 && a1 == 168) ||
            (a0 == 169 && a1 == 254) ||
            (a0 == 100 && a1 in 64..127)
    }

    /** An IP literal parsed without any DNS lookup, or null for a host name. */
    private fun ipLiteral(h: String): InetAddress? = when {
        IPV4.matches(h) -> runCatching {
            InetAddress.getByAddress(h.split('.').map { it.toInt().also { n -> require(n in 0..255) }.toByte() }.toByteArray())
        }.getOrNull()
        h.contains(':') -> runCatching { InetAddress.getByName(h) }.getOrNull()
        else -> null
    }
}
