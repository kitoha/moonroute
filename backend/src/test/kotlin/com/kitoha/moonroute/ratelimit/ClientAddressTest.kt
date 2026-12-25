package com.kitoha.moonroute.ratelimit

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.mock.web.MockHttpServletRequest
import kotlin.test.Test
import kotlin.test.assertEquals

class ClientAddressTest {
    @ParameterizedTest
    @CsvSource(
        "0, '1.1.1.1', 10.0.0.1",
        "1, '9.9.9.9, 1.1.1.1', 1.1.1.1",
        "2, '9.9.9.9, 1.1.1.1, 2.2.2.2', 1.1.1.1",
        "2, '1.1.1.1', 10.0.0.1",
        "1, 'not-an-address', 10.0.0.1",
        "1, , 10.0.0.1",
    )
    fun trustsOnlyAddressesAddedByOurProxies(proxies: Int, forwardedFor: String?, expected: String) {
        assertEquals(expected, addressOf(proxies, forwardedFor))
    }

    @Test
    fun treatsOneIpv6NetworkAsOneClient() {
        assertEquals(addressOf(1, "2001:db8:1:2::1"), addressOf(1, "2001:db8:1:2:ffff::9"))
    }

    private fun addressOf(proxies: Int, forwardedFor: String?): String {
        val request = MockHttpServletRequest().apply {
            remoteAddr = "10.0.0.1"
            forwardedFor?.let { addHeader("X-Forwarded-For", it) }
        }
        return ClientAddress.of(request, proxies)
    }
}
