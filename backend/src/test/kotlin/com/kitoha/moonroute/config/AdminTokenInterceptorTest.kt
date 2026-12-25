package com.kitoha.moonroute.config

import com.kitoha.moonroute.error.ApiException
import com.kitoha.moonroute.error.ErrorCode
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AdminTokenInterceptorTest {
    @Test
    fun acceptsMatchingToken() {
        assertTrue(handle("admin", "admin"))
    }

    @ParameterizedTest
    @CsvSource("'', ''", "' ', ' '", "'', admin", "admin, ''", "admin, Admin", "admin,")
    fun rejectsOtherTokensAndUnsetAdminToken(configured: String, sent: String?) {
        assertEquals(ErrorCode.UNAUTHORIZED, assertFailsWith<ApiException> { handle(configured, sent) }.code)
    }

    private fun handle(configured: String, sent: String?): Boolean {
        val request = MockHttpServletRequest().apply { sent?.let { addHeader("X-Admin-Token", it) } }
        return AdminTokenInterceptor(configured).preHandle(request, MockHttpServletResponse(), Unit)
    }
}
