package com.kitoha.moonroute.ratelimit

import jakarta.servlet.http.HttpServletRequest
import java.net.Inet6Address
import java.net.InetAddress

private const val FORWARDED_FOR = "X-Forwarded-For"
private const val IPV6_NETWORK_BYTES = 8
private const val IPV6_SITE_BYTES = 6
private const val IPV6_SITE_LIMIT_MULTIPLIER = 10

data class ClientNetwork(val address: String, val limitMultiplier: Int = 1)

object ClientAddress {
    fun networksFromNarrowest(request: HttpServletRequest, trustedProxyCount: Int): List<ClientNetwork> {
        val forwarded = request.getHeaders(FORWARDED_FOR).toList().flatMap { it.split(',') }.map { it.trim() }
        val client = forwarded.getOrNull(forwarded.size - trustedProxyCount)
        return client?.let(::networksOf) ?: networksOf(request.remoteAddr) ?: listOf(ClientNetwork(request.remoteAddr))
    }

    private fun networksOf(address: String): List<ClientNetwork>? {
        val parsed = runCatching { InetAddress.ofLiteral(address) }.getOrNull() ?: return null
        if (parsed !is Inet6Address) return listOf(ClientNetwork(parsed.hostAddress))
        return listOf(
            ClientNetwork(parsed.prefix(IPV6_NETWORK_BYTES)),
            ClientNetwork(parsed.prefix(IPV6_SITE_BYTES), IPV6_SITE_LIMIT_MULTIPLIER),
        )
    }

    private fun Inet6Address.prefix(byteCount: Int) = address.take(byteCount).joinToString("") { "%02x".format(it) }
}
