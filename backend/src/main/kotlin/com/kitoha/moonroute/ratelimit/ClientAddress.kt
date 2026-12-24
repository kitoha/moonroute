package com.kitoha.moonroute.ratelimit

import jakarta.servlet.http.HttpServletRequest
import java.net.Inet6Address
import java.net.InetAddress

private const val FORWARDED_FOR = "X-Forwarded-For"
private const val IPV6_NETWORK_BYTES = 8

object ClientAddress {
    fun of(request: HttpServletRequest, trustedProxyCount: Int): String {
        val forwarded = request.getHeaders(FORWARDED_FOR).toList().flatMap { it.split(',') }.map { it.trim() }
        val client = forwarded.getOrNull(forwarded.size - trustedProxyCount)
        return client?.let(::networkOf) ?: networkOf(request.remoteAddr) ?: request.remoteAddr
    }

    private fun networkOf(address: String): String? {
        val parsed = runCatching { InetAddress.ofLiteral(address) }.getOrNull() ?: return null
        if (parsed !is Inet6Address) return parsed.hostAddress
        return parsed.address.take(IPV6_NETWORK_BYTES).joinToString("") { "%02x".format(it) }
    }
}
