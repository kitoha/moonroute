package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.TestcontainersConfiguration
import com.kitoha.moonroute.lasttrain.GeoPoint
import com.kitoha.moonroute.lasttrain.LastTrainQuery
import com.kitoha.moonroute.lasttrain.LastTrainResult
import com.kitoha.moonroute.lasttrain.LegType
import com.kitoha.moonroute.lasttrain.RouteLeg
import com.kitoha.moonroute.lasttrain.RouteSummary
import com.zaxxer.hikari.HikariDataSource
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import javax.sql.DataSource
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Import(TestcontainersConfiguration::class, MeetingApiTestConfiguration::class)
@SpringBootTest(properties = ["moonroute.last-train.time-limit=500ms"])
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension::class)
class ParticipantApiTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val json: JsonMapper,
    @Autowired private val meetingService: MeetingService,
    @Autowired private val participants: ParticipantRepository,
    @Autowired private val jdbc: JdbcClient,
    @Autowired private val clock: AdjustableClock,
    @Autowired private val lastTrain: ScriptedLastTrain,
    @Autowired private val dataSource: DataSource,
) {
    private lateinit var meeting: CreateMeetingResponse

    @BeforeEach
    fun reset() {
        jdbc.sql("delete from participant").update()
        jdbc.sql("delete from meeting").update()
        clock.now = MEETING_DAY_NOON
        lastTrain.reset()
        meeting = createMeeting()
    }

    @Test
    fun addsParticipantWithCalculatedRoute() {
        lastTrain.answer = { done }

        val added = addSuccessfully(nickname = " 민지 ", label = " 일산동 ")

        assertEquals(setOf("participantId", "editToken", "participant"), added.propertyNames().toSet())
        val participant = added["participant"]
        assertEquals(added["participantId"], participant["id"])
        assertEquals("민지", participant["nickname"].asString())
        assertEquals("일산동", participant["homeLabel"].asString())
        assertEquals("DONE", participant["status"].asString())
        assertEquals("3호선", participant["route"]["legs"][0]["line"].asString())
        val found = findMeeting()
        assertEquals(participant, found["participants"][0])
        assertEquals("2026-12-23T14:12:00Z", found["endAt"].asString())
        assertEquals(
            LastTrainQuery(
                GeoPoint(37.4979, 127.0276),
                GeoPoint(37.6812, 126.7712),
                LocalDate.of(2026, 12, 23),
                DayType.WEEKDAY,
            ),
            lastTrain.queries.single(),
        )
    }

    @Test
    fun storesNeitherTokenNorHomeCoordinates() {
        val editToken = addSuccessfully()["editToken"].asString()

        val row = jdbc.sql("select participant::text from participant").query(String::class.java).single()

        assertTrue(Regex("[A-Za-z0-9_-]{43}").matches(editToken))
        assertTrue(AccessTokens().hash(editToken) in row)
        assertFalse(listOf(editToken, "37.6812", "126.7712").any { it in row })
    }

    @Test
    fun calculatesWithoutHoldingDatabaseConnection() {
        val pool = dataSource.unwrap(HikariDataSource::class.java).hikariPoolMXBean
        var connectionsDuringCalculation = -1
        lastTrain.answer = {
            connectionsDuringCalculation = pool.activeConnections
            done
        }

        addSuccessfully()

        assertEquals(0, connectionsDuringCalculation)
    }

    @Test
    fun loadsTimetableOfTheMeetingDayWithoutHoldingDatabaseConnection() {
        val pool = dataSource.unwrap(HikariDataSource::class.java).hikariPoolMXBean
        var connectionsDuringLoading = -1
        lastTrain.onTimetableLoad = { connectionsDuringLoading = pool.activeConnections }

        assertEquals(204, loadTimetable().status)

        assertEquals(listOf(LocalDate.of(2026, 12, 23) to DayType.WEEKDAY), lastTrain.loadedTimetables)
        assertEquals(0, connectionsDuringLoading)
    }

    @Test
    fun answersNormallyWhenTimetableLoadingFails(output: CapturedOutput) {
        lastTrain.onTimetableLoad = { error("connection lost") }

        assertEquals(204, loadTimetable().status)

        assertTrue("Timetable loading failed" in output.all)
    }

    @Test
    fun loadsTimetableOnlyForOpenMeeting() {
        assertProblem(loadTimetable("zzzzzzzz"), 404, "MEETING_NOT_FOUND")
        clock.now = Instant.parse("2026-12-25T15:00:00Z")
        assertProblem(loadTimetable(), 410, "MEETING_EXPIRED")

        assertTrue(lastTrain.loadedTimetables.isEmpty())
    }

    @Test
    fun savesFailedWhenCalculationThrows() {
        lastTrain.answer = { error("calculation broke") }

        assertFailedAndSaved(addSuccessfully())
    }

    @Test
    fun savesFailedWhenCalculationIsTooSlow() {
        lastTrain.answer = {
            Thread.sleep(10_000)
            done
        }

        assertFailedAndSaved(addSuccessfully())
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            """{}""",
            """{"nickname":"민지"}""",
            """{"nickname":" ","home":{"label":"일산동","lat":37.6,"lng":126.7}}""",
            """{"nickname":"가나다라마바사아자차카타파하가나다라마바사","home":{"label":"일산동","lat":37.6,"lng":126.7}}""",
            """{"nickname":"민지","home":{"label":" ","lat":37.6,"lng":126.7}}""",
            """{"nickname":"민지","home":{"label":"일산동","lat":12.3456,"lng":126.7}}""",
            """{"nickname":"민지","home":{"label":"일산동","lat":37.6,"lng":12.3456}}""",
            """{"nickname":"민지","home":{"label":"일산동","lat":"12.3456","lng":126.7}}""",
        ],
    )
    fun rejectsInvalidRequestWithoutEchoingIt(content: String) {
        val response = add(content)

        assertProblem(response, 400, "INVALID_REQUEST")
        assertFalse("12.3456" in response.contentAsString)
        assertTrue(lastTrain.queries.isEmpty())
    }

    @ParameterizedTest
    @ValueSource(strings = ["\u200B\u3164", "민\u202E지", "민\u200D지"])
    fun rejectsNicknameAndHomeLabelWithInvisibleCharacters(text: String) {
        assertProblem(add(body(nickname = text)), 400, "INVALID_REQUEST")
        assertProblem(add(body(label = text)), 400, "INVALID_REQUEST")
        assertTrue(lastTrain.queries.isEmpty())
    }

    @Test
    fun rejectsThirtyFirstParticipantWithoutCalculating() {
        repeat(30) { addSuccessfully() }
        lastTrain.reset()

        assertProblem(add(body()), 409, "MEETING_FULL")
        assertTrue(lastTrain.queries.isEmpty())
    }

    @Test
    fun keepsLimitUnderConcurrentAdds() {
        repeat(25) { addSuccessfully() }
        val everyoneCalculating = CountDownLatch(12)
        lastTrain.answer = {
            everyoneCalculating.countDown()
            everyoneCalculating.await()
            done
        }

        val statuses = runTogether(12) { add(body()).status }

        assertEquals(mapOf(201 to 5, 409 to 7), statuses.groupingBy { it }.eachCount())
        assertEquals(30, participants.count())
    }

    @Test
    fun calculatesAgainWhenHostMovesMeetingDuringCalculation() {
        val moved = UpdateMeetingRequest("송년회", PlaceRequest("잠실역", 37.5133, 127.1001), LocalDate.of(2026, 12, 24))
        lastTrain.answer = {
            if (lastTrain.queries.size == 1) meetingService.update(meeting.code, meeting.ownerToken, moved)
            done
        }

        addSuccessfully()

        val lastQuery = lastTrain.queries.last()
        assertEquals(2, lastTrain.queries.size)
        assertEquals(GeoPoint(37.5133, 127.1001), lastQuery.place)
        assertEquals(LocalDate.of(2026, 12, 24), lastQuery.meetDate)
        assertEquals(1, participants.count())
    }

    @Test
    fun recalculatesOwnHomeWithEditToken() {
        val added = addSuccessfully()
        lastTrain.reset()
        lastTrain.answer = { done }

        val response = update(added, """{"nickname":" 지훈 ","home":{"label":" 노원역 ","lat":37.6551,"lng":127.0614}}""")

        assertEquals(200, response.status)
        val updated = json.readTree(response.contentAsByteArray)
        assertEquals(added["participantId"], updated["id"])
        assertEquals("지훈", updated["nickname"].asString())
        assertEquals("노원역", updated["homeLabel"].asString())
        assertEquals("DONE", updated["status"].asString())
        assertEquals(updated, findMeeting()["participants"].single())
        assertEquals("2026-12-23T14:12:00Z", findMeeting()["endAt"].asString())
        assertEquals(GeoPoint(37.6551, 127.0614), lastTrain.queries.single().home)
        assertEquals(204, delete(added["participantId"].asString(), editToken = added["editToken"].asString()).status)
    }

    @Test
    fun renamesWithoutCalculatingAgain() {
        lastTrain.answer = { done }
        val added = addSuccessfully()
        lastTrain.reset()

        assertEquals(200, update(added, """{"nickname":"민지B"}""").status)

        val participant = findMeeting()["participants"].single()
        assertEquals("민지B", participant["nickname"].asString())
        assertEquals("일산동", participant["homeLabel"].asString())
        assertEquals(added["participant"]["route"], participant["route"])
        assertTrue(lastTrain.queries.isEmpty())
    }

    @Test
    fun forbidsUpdatingWithoutOwnEditTokenBeforeCalculating() {
        val added = addSuccessfully()
        val othersToken = addSuccessfully()["editToken"].asString()
        lastTrain.reset()

        listOf(null, othersToken, meeting.ownerToken).forEach { token ->
            assertProblem(update(added, body("바뀜"), editToken = token), 403, "FORBIDDEN")
        }
        assertProblem(update(added, body("바뀜"), code = createMeeting().code), 404, "PARTICIPANT_NOT_FOUND")
        assertProblem(update(added, body(nickname = " ")), 400, "INVALID_REQUEST")
        assertProblem(update(added, body(label = " ")), 400, "INVALID_REQUEST")
        assertTrue(lastTrain.queries.isEmpty())
        assertTrue(findMeeting()["participants"].all { it["nickname"].asString() == "민지" })
    }

    @Test
    fun doesNotBringBackParticipantDeletedDuringCalculation() {
        val added = addSuccessfully()
        val id = added["participantId"].asString()
        lastTrain.answer = {
            assertEquals(204, delete(id, ownerToken = meeting.ownerToken).status)
            done
        }

        assertProblem(update(added, body()), 404, "PARTICIPANT_NOT_FOUND")
        assertEquals(0, participants.count())
    }

    @Test
    fun deletesOwnParticipantWithEditToken() {
        lastTrain.answer = { done }
        val added = addSuccessfully()

        assertEquals(204, delete(added["participantId"].asString(), editToken = added["editToken"].asString()).status)

        val found = findMeeting()
        assertEquals(0, found["participantCount"].asInt())
        assertTrue(found["endAt"].isNull)
    }

    @Test
    fun deletesAnyParticipantWithOwnerToken() {
        val id = addSuccessfully()["participantId"].asString()

        assertEquals(204, delete(id, ownerToken = meeting.ownerToken).status)
        assertProblem(delete(id, ownerToken = meeting.ownerToken), 404, "PARTICIPANT_NOT_FOUND")
    }

    @Test
    fun forbidsDeletingWithoutMatchingToken() {
        val id = addSuccessfully()["participantId"].asString()
        val othersToken = addSuccessfully()["editToken"].asString()

        assertProblem(delete(id), 403, "FORBIDDEN")
        assertProblem(delete(id, editToken = othersToken), 403, "FORBIDDEN")
        assertProblem(delete(id, ownerToken = othersToken), 403, "FORBIDDEN")
        assertProblem(delete(id, editToken = meeting.ownerToken), 403, "FORBIDDEN")
        assertProblem(delete(id, ownerToken = createMeeting().ownerToken), 403, "FORBIDDEN")
        assertEquals(2, participants.count())
    }

    @Test
    fun hidesParticipantOfOtherMeeting() {
        val added = addSuccessfully()
        val otherMeeting = createMeeting()

        val response =
            delete(
                added["participantId"].asString(),
                editToken = added["editToken"].asString(),
                ownerToken = otherMeeting.ownerToken,
                code = otherMeeting.code,
            )

        assertProblem(response, 404, "PARTICIPANT_NOT_FOUND")
        assertEquals(1, participants.count())
    }

    @Test
    fun deletesOnceUnderConcurrentDeletes() {
        val id = addSuccessfully()["participantId"].asString()

        val statuses = runTogether(4) { delete(id, ownerToken = meeting.ownerToken).status }

        assertEquals(mapOf(204 to 1, 404 to 3), statuses.groupingBy { it }.eachCount())
    }

    @Test
    fun answersNotFoundForUnknownMeetingOrParticipant() {
        val unknownId = UUID.randomUUID().toString()

        assertProblem(add(body(), code = "zzzz9999"), 404, "MEETING_NOT_FOUND")
        assertProblem(delete(unknownId, code = "zzzz9999"), 404, "MEETING_NOT_FOUND")
        assertProblem(delete(unknownId, ownerToken = meeting.ownerToken), 404, "PARTICIPANT_NOT_FOUND")
        val malformedId = delete("rejected-id", ownerToken = meeting.ownerToken)
        assertProblem(malformedId, 400, "INVALID_REQUEST")
    }

    @Test
    fun closesAddAndDeleteExactlyAtExpiry() {
        val added = addSuccessfully()
        lastTrain.reset()
        clock.now = Instant.parse("2026-12-25T15:00:00Z")

        assertProblem(add(body()), 410, "MEETING_EXPIRED")
        assertProblem(update(added, body()), 410, "MEETING_EXPIRED")
        assertProblem(
            delete(added["participantId"].asString(), editToken = added["editToken"].asString()),
            410,
            "MEETING_EXPIRED",
        )
        assertTrue(lastTrain.queries.isEmpty())
        assertEquals(1, participants.count())
    }

    @Test
    fun doesNotSaveWhenMeetingExpiresDuringCalculation() {
        lastTrain.answer = {
            clock.now = Instant.parse("2026-12-25T15:00:00Z")
            done
        }

        assertProblem(add(body()), 410, "MEETING_EXPIRED")
        assertEquals(0, participants.count())
    }

    @Test
    fun keepsPersonalDataOutOfLogsAndErrors(output: CapturedOutput) {
        lastTrain.answer = { query -> error("failed for ${query.home.lat}, ${query.home.lng}") }
        val added = addSuccessfully(nickname = "비밀닉네임", label = "비밀동네")
        val editToken = added["editToken"].asString()
        val errors =
            listOf(
                add(body(nickname = "비밀닉네임".repeat(5), label = "비밀동네")),
                add(body(label = "비밀동네").dropLast(3)),
                delete(added["participantId"].asString(), editToken = "wrong-secret-token"),
            )

        val exposed = output.all + errors.joinToString { it.contentAsString }

        val secrets =
            listOf(
                "비밀닉네임",
                "비밀동네",
                "강남역",
                "37.6812",
                "126.7712",
                "37.4979",
                "127.0276",
                editToken,
                meeting.ownerToken,
                "wrong-secret-token",
            )
        assertEquals(emptyList(), secrets.filter { it in exposed })
        assertTrue("IllegalStateException" in output.all)
    }

    @Test
    fun requestsDoNotRevealValuesAsText() {
        val home = HomeRequest("비밀동네", 37.6812, 126.7712)

        val text = "${AddParticipantRequest("민지", home)} $home $meeting ${PlaceRequest("강남역", 37.4979, 127.0276)}"

        assertFalse(listOf("비밀동네", "민지", "강남역", "37.", "127.", meeting.ownerToken).any { it in text })
    }

    private val done =
        LastTrainResult(
            status = ParticipantStatus.DONE,
            deadlineAt = Instant.parse("2026-12-23T14:12:00Z"),
            arriveAt = Instant.parse("2026-12-23T15:31:00Z"),
            route =
            RouteSummary(
                listOf(
                    RouteLeg(
                        LegType.SUBWAY,
                        "3호선",
                        "교대",
                        "정발산",
                        Instant.parse("2026-12-23T14:20:00Z"),
                        Instant.parse("2026-12-23T15:25:00Z"),
                    ),
                ),
                null,
            ),
            otherOptions = emptyList(),
            hasEstimate = false,
        )

    private fun createMeeting() = meetingService.create(
        CreateMeetingRequest("강남역 송년회", PlaceRequest("강남역", 37.4979, 127.0276), LocalDate.of(2026, 12, 23)),
    )

    private fun body(nickname: String = "민지", label: String = "일산동") =
        """{"nickname":"$nickname","home":{"label":"$label","lat":37.6812,"lng":126.7712}}"""

    private fun add(content: String, code: String = meeting.code): MockHttpServletResponse = mockMvc
        .post("/api/meetings/$code/participants") {
            contentType = MediaType.APPLICATION_JSON
            this.content = content
        }.andReturn()
        .response

    private fun addSuccessfully(nickname: String = "민지", label: String = "일산동"): JsonNode {
        val response = add(body(nickname, label))
        assertEquals(201, response.status)
        return json.readTree(response.contentAsByteArray)
    }

    private fun update(
        added: JsonNode,
        content: String,
        editToken: String? = added["editToken"].asString(),
        code: String = meeting.code,
    ): MockHttpServletResponse = mockMvc
        .patch("/api/meetings/$code/participants/${added["participantId"].asString()}") {
            contentType = MediaType.APPLICATION_JSON
            this.content = content
            editToken?.let { header("X-Edit-Token", it) }
        }.andReturn()
        .response

    private fun delete(
        id: String,
        editToken: String? = null,
        ownerToken: String? = null,
        code: String = meeting.code,
    ): MockHttpServletResponse = mockMvc
        .delete("/api/meetings/$code/participants/$id") {
            editToken?.let { header("X-Edit-Token", it) }
            ownerToken?.let { header("X-Owner-Token", it) }
        }.andReturn()
        .response

    private fun loadTimetable(code: String = meeting.code): MockHttpServletResponse =
        mockMvc.post("/api/meetings/$code/timetable").andReturn().response

    private fun findMeeting(): JsonNode =
        json.readTree(mockMvc.get("/api/meetings/${meeting.code}").andReturn().response.contentAsByteArray)

    private fun assertFailedAndSaved(added: JsonNode) {
        val participant = added["participant"]
        assertEquals("FAILED", participant["status"].asString())
        assertTrue(listOf("deadlineAt", "arriveAt", "route").all { participant[it].isNull })
        assertEquals(0, participant["otherOptions"].size())
        assertEquals(participant, findMeeting()["participants"][0])
    }

    private fun assertProblem(response: MockHttpServletResponse, status: Int, code: String) {
        assertEquals(status, response.status)
        assertEquals(MediaType.APPLICATION_PROBLEM_JSON_VALUE, response.contentType)
        val problem = json.readTree(response.contentAsByteArray)
        assertEquals(status, problem["status"].asInt())
        assertEquals(code, problem["code"].asString())
    }

    private fun <T> runTogether(count: Int, action: () -> T): List<T> {
        val start = CountDownLatch(1)
        return Executors.newFixedThreadPool(count).use { pool ->
            val running =
                List(count) {
                    pool.submit(
                        Callable {
                            start.await()
                            action()
                        },
                    )
                }
            start.countDown()
            running.map { it.get() }
        }
    }
}
