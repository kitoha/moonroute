package com.kitoha.moonroute.meeting

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccessTokensTest {
    private val tokens = AccessTokens()

    @Test
    fun hashesWithSha256Hex() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", tokens.hash("abc"))
    }

    @Test
    fun matchesOnlyIssuedToken() {
        val token = tokens.issue()

        assertTrue(tokens.matches(token, tokens.hash(token)))
        assertFalse(tokens.matches(tokens.issue(), tokens.hash(token)))
        assertFalse(tokens.matches(null, tokens.hash(token)))
        assertFalse(tokens.matches(token, null))
        assertFalse(tokens.matches(tokens.hash(token), tokens.hash(token)))
    }
}
