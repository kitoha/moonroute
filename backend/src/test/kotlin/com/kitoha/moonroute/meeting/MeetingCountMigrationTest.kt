package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.TestcontainersConfiguration
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.simple.JdbcClient
import javax.sql.DataSource
import kotlin.test.assertEquals

private const val SCHEMA = "with_existing_meetings"

@Import(TestcontainersConfiguration::class)
@SpringBootTest
class MeetingCountMigrationTest(
    @Autowired private val dataSource: DataSource,
    @Autowired private val jdbc: JdbcClient,
) {
    @Test
    fun startsFromMeetingsCreatedBeforeMigrationByKoreanDate() {
        migrateTo("6")
        saveMeeting("aaaaaaaa", createdAt = "2026-12-23T14:59:59Z")
        saveMeeting("bbbbbbbb", createdAt = "2026-12-23T15:00:00Z")
        saveMeeting("cccccccc", createdAt = "2026-12-24T14:59:59Z")

        migrateTo("7")

        val created = jdbc
            .sql("select created_on, meeting_count from $SCHEMA.meeting_creation_count order by created_on")
            .query { row, _ -> row.getString(1) to row.getInt(2) }
            .list()
        assertEquals(listOf("2026-12-23" to 1, "2026-12-24" to 2), created)
        assertEquals(3, countRows("meeting"))
        assertEquals(0, countRows("meeting_daily_count"))
    }

    private fun migrateTo(version: String) {
        Flyway.configure().dataSource(dataSource).schemas(SCHEMA).target(version).load().migrate()
    }

    private fun saveMeeting(code: String, createdAt: String) = jdbc
        .sql(
            """
            insert into $SCHEMA.meeting
                (id, code, place_name, place_lat, place_lng, meet_date, day_type, created_at, expires_at)
            values (gen_random_uuid(), :code, '강남역', 37.4979, 127.0276, '2026-12-24', 'WEEKDAY',
                :createdAt::timestamptz, '2026-12-26T15:00:00Z')
            """.trimIndent(),
        ).param("code", code)
        .param("createdAt", createdAt)
        .update()

    private fun countRows(table: String): Int =
        jdbc.sql("select count(*) from $SCHEMA.$table").query(Int::class.java).single()
}
