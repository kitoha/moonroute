package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.TestcontainersConfiguration
import com.kitoha.moonroute.lasttrain.LegType
import com.kitoha.moonroute.lasttrain.RouteLeg
import com.kitoha.moonroute.lasttrain.RouteOption
import com.kitoha.moonroute.lasttrain.RouteOptionType
import com.kitoha.moonroute.lasttrain.RouteSummary
import jakarta.persistence.EntityManagerFactory
import org.hibernate.SessionFactory
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.MediaType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.ObjectNode
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@Import(TestcontainersConfiguration::class, MeetingApiTestConfiguration::class)
@SpringBootTest(properties = ["spring.jpa.properties.hibernate.generate_statistics=true"])
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension::class)
class MeetingApiTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val json: JsonMapper,
    @Autowired private val meetingService: MeetingService,
    @Autowired private val meetings: MeetingRepository,
    @Autowired private val participants: ParticipantRepository,
    @Autowired private val jdbc: JdbcClient,
    @Autowired private val clock: AdjustableClock,
    @Autowired private val linkCodes: ScriptedLinkCodes,
    @Autowired private val entityManagerFactory: EntityManagerFactory,
) {
    @BeforeEach
    fun reset() {
        jdbc.sql("delete from participant").update()
        jdbc.sql("delete from meeting").update()
        clock.now = MEETING_DAY_NOON
        linkCodes.reset()
    }

    @Test
    fun createsMeetingAndStoresOnlyTokenHash() {
        val created = create(body(title = "  강남역 송년회  ", placeName = " 강남역 "))

        val code = created["code"].asString()
        val ownerToken = created["ownerToken"].asString()
        assertEquals(setOf("code", "ownerToken"), created.propertyNames().toSet())
        assertTrue(Regex("[a-z0-9]{8}").matches(code))
        assertTrue(Regex("[A-Za-z0-9_-]{43}").matches(ownerToken))
        val saved = assertNotNull(meetings.findByCode(code))
        assertEquals("강남역 송년회", saved.title)
        assertEquals("강남역", saved.placeName)
        assertEquals(AccessTokens().hash(ownerToken), saved.ownerTokenHash)
        assertNotEquals(ownerToken, saved.ownerTokenHash)
    }

    @Test
    fun judgesHolidayWhenCreating() {
        val code = create(body(meetDate = "2026-12-25"))["code"].asString()

        assertEquals("HOLIDAY", find(code)["dayType"].asString())
    }

    @ParameterizedTest
    @CsvSource(
        "2026-12-21, 400",
        "2026-12-22, 201",
        "2027-12-23, 201",
        "2027-12-24, 400",
    )
    fun acceptsDatesFromYesterdayToOneYearLater(meetDate: String, expectedStatus: Int) {
        mockMvc
            .post("/api/meetings") {
                contentType = MediaType.APPLICATION_JSON
                content = body(meetDate = meetDate)
            }.andExpect { status { isEqualTo(expectedStatus) } }
    }

    @Test
    fun judgesTodayInSeoul() {
        clock.now = Instant.parse("2026-12-23T15:00:00Z")

        expectInvalid(body(meetDate = "2026-12-22"))
        create(body(meetDate = "2027-12-24"))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            """{}""",
            """{"title":"REJECTED""",
            """{"title":null,"place":{"name":"강남역","lat":37.5,"lng":127.0},"meetDate":"2026-12-23"}""",
            """{"title":"송년회","meetDate":"2026-12-23"}""",
            """{"title":"송년회","place":{"name":"강남역","lat":37.5},"meetDate":"2026-12-23"}""",
            """{"title":"송년회","place":{"name":"강남역","lat":"REJECTED","lng":127.0},"meetDate":"2026-12-23"}""",
            """{"title":"송년회","place":{"name":"강남역","lat":"NaN","lng":127.0},"meetDate":"2026-12-23"}""",
            """{"title":"송년회","place":{"name":"강남역","lat":32.99,"lng":127.0},"meetDate":"2026-12-23"}""",
            """{"title":"송년회","place":{"name":"강남역","lat":39.01,"lng":127.0},"meetDate":"2026-12-23"}""",
            """{"title":"송년회","place":{"name":"강남역","lat":37.5,"lng":123.99},"meetDate":"2026-12-23"}""",
            """{"title":"송년회","place":{"name":"강남역","lat":37.5,"lng":132.01},"meetDate":"2026-12-23"}""",
            """{"title":"송년회","place":{"name":"  ","lat":37.5,"lng":127.0},"meetDate":"2026-12-23"}""",
            """{"title":"   ","place":{"name":"강남역","lat":37.5,"lng":127.0},"meetDate":"2026-12-23"}""",
            """{"title":"송년\u0000회","place":{"name":"강남역","lat":37.5,"lng":127.0},"meetDate":"2026-12-23"}""",
            """{"title":"송년회","place":{"name":"강남역","lat":37.5,"lng":127.0},"meetDate":"REJECTED"}""",
        ],
    )
    fun rejectsInvalidRequestWithoutEchoingIt(content: String) {
        val response = expectInvalid(content)

        assertFalse("REJECTED" in response)
        assertEquals(0, meetings.count())
    }

    @ParameterizedTest
    @ValueSource(strings = ["\u200B\u3164", "송년\u202E회", "송년\u200D회"])
    fun rejectsTitleAndPlaceNameWithInvisibleCharacters(text: String) {
        expectInvalid(body(title = text))
        expectInvalid(body(placeName = text))
    }

    @Test
    fun keepsEmojiInTitleAndPlaceName() {
        val code = create(body(title = "👨\u200D👩\u200D👧 송년회 🇰🇷", placeName = "강남역 ❤\uFE0F"))["code"].asString()

        val found = find(code)
        assertEquals("👨\u200D👩\u200D👧 송년회 🇰🇷", found["title"].asString())
        assertEquals("강남역 ❤\uFE0F", found["placeName"].asString())
    }

    @Test
    fun checksLengthAfterTrimming() {
        create(body(title = " ${"가".repeat(50)} ", placeName = " ${"나".repeat(100)} "))
        expectInvalid(body(title = "가".repeat(51)))
        expectInvalid(body(placeName = "나".repeat(101)))
    }

    @Test
    fun answersProblemForUnsupportedMethodAndMediaType() {
        mockMvc.put("/api/meetings").andExpect {
            status { isMethodNotAllowed() }
            content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
        }
        mockMvc
            .post("/api/meetings") {
                contentType = MediaType.TEXT_PLAIN
                content = "x"
            }.andExpect { status { isUnsupportedMediaType() } }
    }

    @Test
    fun retriesWithNewCodeWhenCodeIsTaken() {
        linkCodes.reset("aaaaaaaa")
        create(body())
        linkCodes.reset("aaaaaaaa", "aaaaaaaa", "aaaaaaaa", "aaaaaaaa", "bbbbbbbb")

        assertEquals("bbbbbbbb", create(body())["code"].asString())
        assertEquals(5, linkCodes.generatedCount)
    }

    @Test
    fun givesUpAfterFiveTakenCodes() {
        linkCodes.reset("aaaaaaaa")
        create(body())
        linkCodes.reset("aaaaaaaa", "aaaaaaaa", "aaaaaaaa", "aaaaaaaa", "aaaaaaaa", "bbbbbbbb")

        assertFailsWith<IllegalStateException> { meetingService.create(request("송년회")) }
        assertEquals(5, linkCodes.generatedCount)
        assertEquals(1, meetings.count())
    }

    @Test
    fun doesNotRetryOtherDatabaseErrorsNorLogRowValues(output: CapturedOutput) {
        jdbc.sql("alter table meeting add constraint reject_test_title check (title <> '저장거절')").update()
        try {
            val failure = assertFailsWith<DataIntegrityViolationException> { meetingService.create(request("저장거절")) }

            assertEquals(1, linkCodes.generatedCount)
            val everything = output.all + failure.stackTraceToString()
            assertTrue("reject_test_title" in everything)
            assertFalse(listOf("저장거절", "강남역", "37.4979", "127.0276").any { it in everything })
        } finally {
            jdbc.sql("alter table meeting drop constraint reject_test_title").update()
        }
    }

    @Test
    fun findsMeetingWithParticipantsInDeadlineOrder() {
        val code = create(body())["code"].asString()
        val meeting = meetings.findByCode(code)!!
        val route = RouteSummary(listOf(leg), null)
        val option =
            RouteOption(
                RouteOptionType.LAST_RESORT,
                Instant.parse("2026-12-23T14:20:00Z"),
                Instant.parse("2026-12-23T17:00:00Z"),
                emptyList(),
            )
        saveParticipant(meeting, "미지원", ParticipantStatus.UNSUPPORTED, null)
        saveParticipant(meeting, "실패", ParticipantStatus.FAILED, null)
        saveParticipant(
            meeting,
            "부분",
            ParticipantStatus.PARTIAL,
            "2026-12-23T15:05:00Z",
            route.copy(remainingMeters = 900),
        )
        saveParticipant(meeting, "민지", ParticipantStatus.DONE, "2026-12-23T14:12:00Z", route, listOf(option))

        val found = find(code)
        val summary = (found.deepCopy() as ObjectNode).apply { remove("participants") }

        assertEquals<JsonNode>(
            json.readTree(
                """
                {"code":"$code","title":"강남역 송년회","placeName":"강남역","meetDate":"2026-12-23","dayType":"WEEKDAY",
                "expiresAt":"2026-12-25T15:00:00Z","endAt":"2026-12-23T14:12:00Z","participantCount":4,"calculatedCount":2}
                """.trimIndent(),
            ),
            summary,
        )
        assertEquals(listOf("민지", "부분", "미지원", "실패"), found["participants"].values().map { it["nickname"].asString() })
        val first = (found["participants"][0] as ObjectNode).apply { remove("id") }
        assertEquals<JsonNode>(
            json.readTree(
                """
                {"nickname":"민지","homeLabel":"일산동","status":"DONE","deadlineAt":"2026-12-23T14:12:00Z",
                "arriveAt":"2026-12-23T15:31:00Z","hasEstimate":false,
                "route":{"legs":[{"type":"SUBWAY","line":"3호선","from":"교대","to":"정발산",
                "departAt":"2026-12-23T14:20:00Z","arriveAt":"2026-12-23T15:25:00Z"}],"remainingMeters":null},
                "otherOptions":[{"type":"LAST_RESORT","deadlineAt":"2026-12-23T14:20:00Z",
                "arriveAt":"2026-12-23T17:00:00Z","legs":[]}]}
                """.trimIndent(),
            ),
            first,
        )
        assertEquals(900, found["participants"][1]["route"]["remainingMeters"].asInt())
        assertTrue(found["participants"][2]["route"].isNull)
        assertEquals(0, found["participants"][2]["otherOptions"].size())
    }

    @Test
    fun leavesWalkableParticipantOutOfEndTime() {
        val code = create(body())["code"].asString()
        val meeting = meetings.findByCode(code)!!
        saveParticipant(meeting, "하늘", ParticipantStatus.WALKABLE, null)

        assertTrue(find(code)["endAt"].isNull)

        saveParticipant(meeting, "민지", ParticipantStatus.DONE, "2026-12-23T14:12:00Z", RouteSummary(listOf(leg), null))
        val found = find(code)

        assertEquals("2026-12-23T14:12:00Z", found["endAt"].asString())
        assertEquals(2, found["participantCount"].asInt())
        assertEquals(1, found["calculatedCount"].asInt())
        assertEquals("WALKABLE", found["participants"][1]["status"].asString())
    }

    @Test
    fun findsEmptyMeetingWithoutEndTime() {
        val found = find(create(body())["code"].asString())

        assertTrue(found["endAt"].isNull)
        assertEquals(0, found["participantCount"].asInt())
        assertEquals(0, found["participants"].size())
    }

    @Test
    fun readsMeetingAndParticipantsWithTwoStatements() {
        val code = create(body())["code"].asString()
        val meeting = meetings.findByCode(code)!!
        repeat(3) { saveParticipant(meeting, "참석자$it", ParticipantStatus.DONE, "2026-12-23T14:12:00Z") }
        val statistics = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        statistics.clear()

        find(code)

        assertEquals(2, statistics.prepareStatementCount)
    }

    @ParameterizedTest
    @ValueSource(strings = ["zzzz9999", "ZZZZ9999", "short", "%00aaaaaaa"])
    fun answersNotFoundForUnknownCode(code: String) {
        mockMvc.get(URI("/api/meetings/$code")).andExpect {
            status { isNotFound() }
            content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.status") { value(404) }
            jsonPath("$.code") { value("MEETING_NOT_FOUND") }
        }
    }

    @Test
    fun closesLinkExactlyAtExpiry() {
        val code = create(body())["code"].asString()

        clock.now = Instant.parse("2026-12-25T14:59:59.999Z")
        find(code)

        clock.now = Instant.parse("2026-12-25T15:00:00Z")
        mockMvc.get("/api/meetings/$code").andExpect {
            status { isGone() }
            jsonPath("$.code") { value("MEETING_EXPIRED") }
        }
    }

    @Test
    fun movesMeetingWhileNobodyHasEntered() {
        val created = create(body())

        val updated = json.readTree(
            update(created, body(title = " 신년회 ", placeName = "잠실역", meetDate = "2026-12-25"))
                .andExpect { status { isOk() } }.andReturn().response.contentAsByteArray,
        )

        assertEquals(updated, find(created["code"].asString()))
        assertEquals("신년회", updated["title"].asString())
        assertEquals("잠실역", updated["placeName"].asString())
        assertEquals("HOLIDAY", updated["dayType"].asString())
        assertEquals("2026-12-27T15:00:00Z", updated["expiresAt"].asString())
    }

    @Test
    fun changesOnlyTitleAfterSomeoneEntered() {
        val created = create(body())
        val code = created["code"].asString()
        saveParticipant(meetings.findByCode(code)!!, "민지", ParticipantStatus.DONE, "2026-12-23T14:12:00Z")
        val newPlace = """{"title":"바뀜","place":{"name":"잠실역","lat":37.5133,"lng":127.1001}}"""

        listOf(newPlace, """{"title":"바뀜","meetDate":"2026-12-24"}""").forEach {
            update(created, it).andExpect {
                status { isConflict() }
                jsonPath("$.code") { value("MEETING_HAS_PARTICIPANTS") }
            }
        }
        assertEquals("강남역 송년회", find(code)["title"].asString())

        update(created, """{"title":"신년회","meetDate":"2026-12-23"}""").andExpect { status { isOk() } }
        assertEquals("신년회", find(code)["title"].asString())
        assertEquals(1, find(code)["participantCount"].asInt())
    }

    @Test
    fun rejectsInvalidMeetingChange() {
        val created = create(body())

        listOf(""" {"title":" "} """, """{"title":"송년회","meetDate":"2026-12-21"}""").forEach {
            update(created, it).andExpect { status { isBadRequest() } }
        }
        assertEquals("2026-12-23", find(created["code"].asString())["meetDate"].asString())
    }

    @Test
    fun deletesMeetingWithItsParticipants() {
        val created = create(body())
        val other = create(body())["code"].asString()
        val code = created["code"].asString()
        listOf(code, other).forEach {
            saveParticipant(meetings.findByCode(it)!!, "민지", ParticipantStatus.DONE, "2026-12-23T14:12:00Z")
        }

        delete(created).andExpect { status { isNoContent() } }

        delete(created).andExpect { status { isNotFound() } }
        assertEquals(1, participants.count())
        assertEquals(1, find(other)["participantCount"].asInt())
    }

    @Test
    fun letsOnlyTheHostChangeOrDelete() {
        val created = create(body())
        val othersToken = create(body())["ownerToken"].asString()

        listOf(null, othersToken).forEach { token ->
            update(created, body(title = "바뀜"), token).andExpect { status { isForbidden() } }
            delete(created, token).andExpect { status { isForbidden() } }
        }
        assertEquals("강남역 송년회", find(created["code"].asString())["title"].asString())

        clock.now = Instant.parse("2026-12-25T15:00:00Z")
        update(created, body()).andExpect { status { isGone() } }
        delete(created).andExpect { status { isGone() } }
    }

    private fun update(created: JsonNode, content: String, ownerToken: String? = created["ownerToken"].asString()) =
        mockMvc.patch("/api/meetings/${created["code"].asString()}") {
            contentType = MediaType.APPLICATION_JSON
            this.content = content
            ownerToken?.let { header("X-Owner-Token", it) }
        }

    private fun delete(created: JsonNode, ownerToken: String? = created["ownerToken"].asString()) =
        mockMvc.delete("/api/meetings/${created["code"].asString()}") {
            ownerToken?.let { header("X-Owner-Token", it) }
        }

    private val leg =
        RouteLeg(
            LegType.SUBWAY,
            "3호선",
            "교대",
            "정발산",
            Instant.parse("2026-12-23T14:20:00Z"),
            Instant.parse("2026-12-23T15:25:00Z"),
        )

    private fun request(title: String) =
        CreateMeetingRequest(title, PlaceRequest("강남역", 37.4979, 127.0276), LocalDate.of(2026, 12, 23))

    private fun body(title: String = "강남역 송년회", placeName: String = "강남역", meetDate: String = "2026-12-23") =
        """{"title":"$title","place":{"name":"$placeName","lat":37.4979,"lng":127.0276},"meetDate":"$meetDate"}"""

    private fun create(content: String): JsonNode {
        val response =
            mockMvc
                .post("/api/meetings") {
                    contentType = MediaType.APPLICATION_JSON
                    this.content = content
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        return json.readTree(response.contentAsByteArray)
    }

    private fun expectInvalid(content: String): String = mockMvc
        .post("/api/meetings") {
            contentType = MediaType.APPLICATION_JSON
            this.content = content
        }.andExpect {
            status { isBadRequest() }
            content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("INVALID_REQUEST") }
        }.andReturn()
        .response.contentAsString

    private fun find(code: String): JsonNode {
        val response =
            mockMvc
                .get("/api/meetings/$code")
                .andExpect { status { isOk() } }
                .andReturn()
                .response
        return json.readTree(response.contentAsByteArray)
    }

    private fun saveParticipant(
        meeting: Meeting,
        nickname: String,
        status: ParticipantStatus,
        deadlineAt: String?,
        route: RouteSummary? = null,
        otherOptions: List<RouteOption> = emptyList(),
    ) = participants.save(
        Participant(
            meeting = meeting,
            nickname = nickname,
            homeLabel = "일산동",
            editTokenHash = null,
            status = status,
            deadlineAt = deadlineAt?.let(Instant::parse),
            arriveAt = deadlineAt?.let { Instant.parse("2026-12-23T15:31:00Z") },
            hasEstimate = false,
            routeSummary = route,
            otherOptions = otherOptions,
        ),
    )
}
