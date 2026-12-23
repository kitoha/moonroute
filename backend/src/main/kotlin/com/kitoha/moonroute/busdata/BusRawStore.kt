package com.kitoha.moonroute.busdata

import com.kitoha.moonroute.meeting.DayType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

private const val ROUTE_LIST_ID = "ROUTE_LIST"

data class StoredResponse(val body: String, val fetchedAt: Instant)

@Repository
class BusRawStore(private val jdbc: JdbcClient) {
    fun routeList(dayType: DayType): StoredResponse? = find(ROUTE_LIST_ID, dayType)

    fun saveRouteList(dayType: DayType, body: String, fetchedAt: Instant) =
        save(ROUTE_LIST_ID, dayType, body, fetchedAt)

    fun routeStops(routeId: String, dayType: DayType): StoredResponse? = find(routeId, dayType)

    fun saveRouteStops(routeId: String, dayType: DayType, body: String, fetchedAt: Instant) =
        save(routeId, dayType, body, fetchedAt)

    fun routeIdsReceivedSince(collectionStartedAt: Instant, dayType: DayType): Set<String> = jdbc
        .sql(
            """
            select source_route_id from bus_api_response
            where day_type = :dayType and fetched_at >= :startedAt and source_route_id <> :routeListId
            """.trimIndent(),
        ).param("dayType", dayType.name)
        .param("startedAt", collectionStartedAt.atUtc())
        .param("routeListId", ROUTE_LIST_ID)
        .query(String::class.java)
        .list()
        .filterNotNull()
        .toSet()

    fun reserveCall(date: LocalDate, dailyCap: Int): Boolean = jdbc
        .sql(
            """
            insert into bus_api_usage (call_date, call_count) values (:date, 1)
            on conflict (call_date) do update set call_count = bus_api_usage.call_count + 1
            where bus_api_usage.call_count < :dailyCap
            """.trimIndent(),
        ).param("date", date)
        .param("dailyCap", dailyCap)
        .update() == 1

    fun callsOn(date: LocalDate): Int = jdbc
        .sql("select call_count from bus_api_usage where call_date = :date")
        .param("date", date)
        .query(Int::class.java)
        .optional()
        .orElse(0)

    fun tryLock(holder: UUID, now: Instant, until: Instant): Boolean = jdbc
        .sql(
            """
            insert into bus_data_lock (id, holder, locked_until) values (1, :holder, :until)
            on conflict (id) do update set holder = excluded.holder, locked_until = excluded.locked_until
            where bus_data_lock.locked_until <= :now
            """.trimIndent(),
        ).param("holder", holder)
        .param("until", until.atUtc())
        .param("now", now.atUtc())
        .update() == 1

    fun unlock(holder: UUID) {
        jdbc.sql("delete from bus_data_lock where holder = :holder").param("holder", holder).update()
    }

    private fun find(id: String, dayType: DayType): StoredResponse? = jdbc
        .sql(
            """
            select body::text as body, fetched_at from bus_api_response
            where source_route_id = :id and day_type = :dayType
            """.trimIndent(),
        ).param("id", id)
        .param("dayType", dayType.name)
        .query { row, _ ->
            StoredResponse(
                row.getString("body"),
                row.getObject("fetched_at", OffsetDateTime::class.java).toInstant(),
            )
        }.optional()
        .orElse(null)

    private fun save(id: String, dayType: DayType, body: String, fetchedAt: Instant) {
        jdbc
            .sql(
                """
                insert into bus_api_response (source_route_id, day_type, body, fetched_at)
                values (:id, :dayType, cast(:body as jsonb), :fetchedAt)
                on conflict (source_route_id, day_type) do update
                set body = excluded.body, fetched_at = excluded.fetched_at
                """.trimIndent(),
            ).param("id", id)
            .param("dayType", dayType.name)
            .param("body", body)
            .param("fetchedAt", fetchedAt.atUtc())
            .update()
    }

    private fun Instant.atUtc(): OffsetDateTime = atOffset(ZoneOffset.UTC)
}
