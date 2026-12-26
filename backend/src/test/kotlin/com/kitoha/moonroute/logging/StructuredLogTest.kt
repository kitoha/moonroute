package com.kitoha.moonroute.logging

import com.kitoha.moonroute.meeting.CalculationRecord
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.slf4j.LoggerFactory
import org.springframework.boot.logging.LoggingInitializationContext
import org.springframework.boot.logging.LoggingSystem
import org.springframework.boot.logging.LoggingSystemProperties
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.mock.env.MockEnvironment
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@ExtendWith(OutputCaptureExtension::class)
class StructuredLogTest {
    private val loggingSystem = LoggingSystem.get(javaClass.classLoader)

    @AfterEach
    fun restorePlainLogs() = start(MockEnvironment())

    @Test
    fun writesCalculationAsNumbersInOneJsonLine(output: CapturedOutput) {
        startStructured()

        CalculationRecord().apply { measureWait { Thread.sleep(20) } }.finish("DONE")

        val record = output.jsonLines().single { it["event"]?.asString() == "last_train_calculation" }
        assertEquals("DONE", record["outcome"].asString())
        assertEquals("INFO", record["severity"].asString())
        assertTrue(record["waitMs"].isNumber && record["waitMs"].asLong() >= 20)
        assertTrue(record["totalMs"].isNumber && record["totalMs"].asLong() >= record["waitMs"].asLong())
        assertTrue(record["heapUsedMb"].isNumber && record["heapUsedMb"].asLong() > 0)
    }

    @Test
    fun namesSeverityAsCloudLoggingExpects(output: CapturedOutput) {
        startStructured()
        val log = LoggerFactory.getLogger(javaClass)

        log.warn("careful")
        log.error("broken", IllegalStateException("cause"))

        val (warning, error) = output.jsonLines().filter { it["message"].asString() in setOf("careful", "broken") }
        assertEquals("WARNING", warning["severity"].asString())
        assertEquals("ERROR", error["severity"].asString())
        assertTrue("IllegalStateException" in error["stack_trace"].asString())
    }

    private fun startStructured() = start(
        MockEnvironment()
            .withProperty("logging.structured.format.console", "logstash")
            .withProperty("logging.structured.json.customizer", CloudLoggingSeverity::class.java.name),
    )

    private fun start(environment: MockEnvironment) {
        System.clearProperty("CONSOLE_LOG_STRUCTURED_FORMAT")
        LoggingSystemProperties(environment).apply()
        loggingSystem.cleanUp()
        loggingSystem.beforeInitialize()
        loggingSystem.initialize(LoggingInitializationContext(environment), null, null)
    }

    private fun CapturedOutput.jsonLines(): List<JsonNode> =
        out.lines().filter { it.startsWith("{") }.map(JsonMapper.builder().build()::readTree)
}
