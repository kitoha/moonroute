package com.kitoha.moonroute

import com.kitoha.moonroute.busdata.BusSectionTimeLoadCommand
import com.kitoha.moonroute.timetable.TimetableLoadCommand
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LoadCommandTest {
    @Test
    fun recognizesOptionsThatTurnOnLoadCommands() {
        val commands = listOf(TimetableLoadCommand::class.java, BusSectionTimeLoadCommand::class.java)
        val options = commands.map { it.getAnnotation(ConditionalOnProperty::class.java).value.single() }

        options.forEach {
            assertTrue(isLoadCommand(arrayOf("--spring.main.web-application-type=none", "--$it=/data/file")))
        }
    }

    @Test
    fun leavesOrdinaryServerStartAlone() {
        assertFalse(isLoadCommand(emptyArray()))
        assertFalse(isLoadCommand(arrayOf("--server.port=8081", "--spring.main.web-application-type=none")))
    }
}
