package com.kitoha.moonroute.config

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CrossOriginPropertiesTest {
    private val application = ApplicationContextRunner().withUserConfiguration(CrossOriginConfiguration::class.java)

    @Test
    fun readsCommaSeparatedOrigins() {
        assertEquals(
            listOf("https://moonroute.example", "http://localhost:5173", "https://preview.example:8443"),
            originsOf("https://moonroute.example, http://localhost:5173,https://preview.example:8443"),
        )
    }

    @Test
    fun allowsNoOriginWhenEmpty() {
        assertEquals(emptyList(), originsOf(""))
        application.run { context ->
            assertEquals(emptyList(), context.getBean(CrossOriginProperties::class.java).allowedOrigins)
        }
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "*",
            "null",
            "moonroute.example",
            "https://*.example",
            "https://moonroute.example/",
            "https://moonroute.example/path",
            "https://moonroute.example?a=b",
            "https://moonroute.example#a",
            "https://user@moonroute.example",
            "https://moonroute.example:443",
            "https://Moonroute.example",
            "https://",
            "http://moonroute.example",
            "ftp://moonroute.example",
            "https://moonroute.example,*",
            "https://moonroute.example,",
            "https://moonroute.example https://other.example",
        ],
    )
    fun failsToStartWithAnythingButExactOrigins(origins: String) {
        application.withPropertyValues("moonroute.cors.allowed-origins=$origins").run { context ->
            assertNotNull(context.startupFailure)
        }
    }

    private fun originsOf(origins: String): List<String> {
        var allowed = emptyList<String>()
        application.withPropertyValues("moonroute.cors.allowed-origins=$origins").run { context ->
            assertNull(context.startupFailure)
            allowed = context.getBean(CrossOriginProperties::class.java).allowedOrigins
        }
        return allowed
    }
}
