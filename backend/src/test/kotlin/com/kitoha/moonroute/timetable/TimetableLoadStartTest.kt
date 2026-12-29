package com.kitoha.moonroute.timetable

import com.kitoha.moonroute.TestcontainersConfiguration
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.ApplicationContext
import org.springframework.context.annotation.Import
import org.springframework.web.context.WebApplicationContext
import kotlin.test.assertFalse

@Import(TestcontainersConfiguration::class)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = ["spring.main.web-application-type=none"],
)
class TimetableLoadStartTest(
    @Autowired private val context: ApplicationContext,
    @Autowired private val loader: TimetableLoader,
) {
    @Test
    fun startsWithoutWebServerToLoadTimetables() {
        assertFalse(context is WebApplicationContext)
    }
}
