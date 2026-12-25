package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.TestcontainersConfiguration
import com.kitoha.moonroute.lasttrain.LastTrainResult
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import java.time.LocalDate
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.test.assertEquals

@Import(TestcontainersConfiguration::class, MeetingApiTestConfiguration::class)
@SpringBootTest(
    properties = ["moonroute.last-train.max-concurrent=1", "moonroute.last-train.waiting-limit=100ms"],
)
@AutoConfigureMockMvc
class CrowdedCalculationTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val meetingService: MeetingService,
    @Autowired private val participants: ParticipantRepository,
    @Autowired private val lastTrain: ScriptedLastTrain,
) {
    @Test
    fun asksToRetryWithoutSavingWhileOtherRequestsKeepWorking() {
        val request = CreateMeetingRequest("송년회", PlaceRequest("강남역", 37.4979, 127.0276), LocalDate.of(2026, 12, 23))
        val code = meetingService.create(request).code
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        lastTrain.answer = {
            started.countDown()
            finish.await()
            LastTrainResult(ParticipantStatus.NO_ROUTE, null, null, null, emptyList(), false)
        }

        Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            val first = executor.submit(Callable { add(code).andReturn().response.status })
            started.await()
            add(code).andExpect {
                status { isServiceUnavailable() }
                header { string("Retry-After", "10") }
                jsonPath("$.code") { value("CALCULATION_BUSY") }
            }
            mockMvc.get("/api/meetings/$code").andExpect { status { isOk() } }
            assertEquals(0, participants.count())

            finish.countDown()
            assertEquals(201, first.get())
        }
        assertEquals(1, participants.count())
    }

    private fun add(code: String) = mockMvc.post("/api/meetings/$code/participants") {
        contentType = MediaType.APPLICATION_JSON
        content = """{"nickname":"민지","home":{"label":"일산동","lat":37.6812,"lng":126.7712}}"""
    }
}
