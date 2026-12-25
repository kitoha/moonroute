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
        assertEquals(listOf(ClientNetwork(expected)), networksOf(proxies, forwardedFor))
    }

    @Test
    fun groupsIpv6ByNetworkAndThenByLooserSite() {
        val expected = listOf(ClientNetwork("20010db800010002"), ClientNetwork("20010db80001", limitMultiplier = 10))

        assertEquals(expected, networksOf(1, "2001:db8:1:2::1"))
        assertEquals(expected, networksOf(1, "2001:db8:1:2:ffff::9"))
    }

    @Test
    fun treatsIpv4WrittenAsIpv6AsIpv4() {
        assertEquals(listOf(ClientNetwork("1.1.1.1")), networksOf(1, "::ffff:1.1.1.1"))
    }

    private fun networksOf(proxies: Int, forwardedFor: String?): List<ClientNetwork> {
        val request = MockHttpServletRequest().apply {
            remoteAddr = "10.0.0.1"
            forwardedFor?.let { addHeader("X-Forwarded-For", it) }
        }
        return ClientAddress.networksFromNarrowest(request, proxies)
    }
}
