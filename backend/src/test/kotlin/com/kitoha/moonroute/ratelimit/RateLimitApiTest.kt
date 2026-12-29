package com.kitoha.moonroute.ratelimit

import com.kitoha.moonroute.TestcontainersConfiguration
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MockMvcResultMatchersDsl
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post

@Import(TestcontainersConfiguration::class, FixedClockConfiguration::class)
@SpringBootTest(properties = ["moonroute.rate-limit.enabled=true", "moonroute.rate-limit.trusted-proxy-count=1"])
@AutoConfigureMockMvc
class RateLimitApiTest(@Autowired private val mockMvc: MockMvc) {
    @Test
    fun rejectsOnlyTheClientAndRequestKindOverTheLimit() {
        repeat(10) { createMeeting("1.1.1.1") { status { isBadRequest() } } }

        createMeeting("1.1.1.1") {
            status { isTooManyRequests() }
            jsonPath("$.code") { value("TOO_MANY_REQUESTS") }
            header { string("Retry-After", "45") }
        }
        createMeeting("9.9.9.9, 1.1.1.1") { status { isTooManyRequests() } }
        createMeeting("2.2.2.2") { status { isBadRequest() } }
        mockMvc.get("/api/meetings/zzzzzzzz") { header("X-Forwarded-For", "1.1.1.1") }
            .andExpect { status { isNotFound() } }
    }

    @Test
    fun limitsHomesAcrossMeetings() {
        repeat(30) { addParticipant("zzzzzz%02d".format(it)).andExpect { status { isBadRequest() } } }

        addParticipant("another1").andExpect { status { isTooManyRequests() } }
        updateParticipant("another1").andExpect { status { isTooManyRequests() } }
    }

    @Test
    fun limitsIpv6SiteAcrossItsNetworksWithoutBlockingOtherSites() {
        repeat(100) { createMeeting("2001:db8:1:%x::1".format(it)) { status { isBadRequest() } } }

        createMeeting("2001:db8:1:ffff::1") { status { isTooManyRequests() } }
        createMeeting("2001:db8:2:1::1") { status { isBadRequest() } }
    }

    @Test
    fun keepsNeighborsOpenWhenOneIpv6NetworkExceedsItsLimit() {
        repeat(10) { createMeeting("2001:db8:3:1::1") { status { isBadRequest() } } }
        repeat(100) { createMeeting("2001:db8:3:1::1") { status { isTooManyRequests() } } }

        createMeeting("2001:db8:3:2::1") { status { isBadRequest() } }
    }

    @Test
    fun leavesHealthCheckAlone() {
        repeat(301) { mockMvc.get("/actuator/health").andExpect { status { isOk() } } }
    }

    private fun createMeeting(forwardedFor: String, expect: MockMvcResultMatchersDsl.() -> Unit) = mockMvc
        .post("/api/meetings") {
            header("X-Forwarded-For", forwardedFor)
            contentType = MediaType.APPLICATION_JSON
            content = "{}"
        }.andExpect(expect)

    private fun updateParticipant(code: String) = mockMvc.patch("/api/meetings/$code/participants/not-a-uuid") {
        header("X-Forwarded-For", "3.3.3.3")
        contentType = MediaType.APPLICATION_JSON
        content = "{}"
    }

    private fun addParticipant(code: String) = mockMvc.post("/api/meetings/$code/participants") {
        header("X-Forwarded-For", "3.3.3.3")
        contentType = MediaType.APPLICATION_JSON
        content = "{}"
    }
}
