package com.kitoha.moonroute.busdata

import com.kitoha.moonroute.meeting.DayType
import com.kitoha.moonroute.meeting.DayTypeResolver
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private const val DAILY_CALL_CAP = 900
private const val MAX_RETRIES = 2
private const val MAX_CONSECUTIVE_FAILURES = 5
private val timeBudget: Duration = Duration.ofMinutes(4)
internal val seoulZone: ZoneId = ZoneId.of("Asia/Seoul")

@Service
class BusDataCollector(
    private val api: BusApi,
    private val store: BusRawStore,
    private val lock: BusDataLock,
    private val dayTypes: DayTypeResolver,
    private val json: JsonMapper,
    private val clock: Clock,
    private val properties: BusDataProperties,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private sealed interface Outcome {
        class Saved(val response: StoredResponse) : Outcome

        class Failed(val reason: String) : Outcome

        class Stopped(val by: CollectStop) : Outcome
    }

    fun collect(limit: Int, fresh: Boolean): CollectReport = lock.withLock {
        collectLocked(limit, fresh).also {
            log.info(
                "버스 원본 수집: {} {}, {}개 받음, {}개 남음, 오늘 {}회 호출",
                it.dayType,
                it.stoppedBy,
                it.receivedCount,
                it.remainingCount,
                it.callsToday,
            )
        }
    }

    private fun collectLocked(limit: Int, fresh: Boolean): CollectReport {
        val deadline = clock.instant() + timeBudget
        val dayType = dayTypes.resolve(today())
        val ongoing = if (fresh) null else store.routeList(dayType)
        val routeList =
            ongoing ?: when (val outcome = startCollection(dayType)) {
                is Outcome.Saved -> outcome.response
                is Outcome.Stopped -> return notStarted(dayType, outcome.by, null)
                is Outcome.Failed -> return notStarted(dayType, CollectStop.ROUTE_LIST_FAILED, outcome.reason)
            }
        return collectRoutes(dayType, routeList, limit, deadline)
    }

    private fun startCollection(dayType: DayType): Outcome = requestAndSave(dayType, api::routeList) { body, at ->
        store.saveRouteList(dayType, body, at)
    }

    private fun collectRoutes(
        dayType: DayType,
        routeList: StoredResponse,
        limit: Int,
        deadline: Instant,
    ): CollectReport {
        val pending = pendingRoutes(dayType, routeList)
        val failed = mutableListOf<FailedRoute>()
        var received = 0
        var consecutiveFailures = 0

        fun report(stoppedBy: CollectStop) = CollectReport(
            dayType = dayType,
            stoppedBy = stoppedBy,
            collectionStartedAt = routeList.fetchedAt,
            receivedCount = received,
            remainingCount = pending.size - received,
            callsToday = store.callsOn(today()),
            failedRoutes = failed,
        )

        pending.forEachIndexed { index, routeId ->
            if (index == limit) return report(CollectStop.REQUESTED_LIMIT)
            if (clock.instant() >= deadline) return report(CollectStop.TIME_BUDGET)
            val outcome =
                requestAndSave(dayType, { api.routeStops(routeId) }) { body, at ->
                    store.saveRouteStops(routeId, dayType, body, at)
                }
            when (outcome) {
                is Outcome.Stopped -> return report(outcome.by)

                is Outcome.Saved -> {
                    received++
                    consecutiveFailures = 0
                }

                is Outcome.Failed -> {
                    failed += FailedRoute(routeId, outcome.reason)
                    consecutiveFailures++
                    if (consecutiveFailures == MAX_CONSECUTIVE_FAILURES) return report(CollectStop.TOO_MANY_FAILURES)
                }
            }
        }
        return report(if (failed.isEmpty()) CollectStop.COMPLETED else CollectStop.SOME_ROUTES_FAILED)
    }

    private fun pendingRoutes(dayType: DayType, routeList: StoredResponse): List<String> {
        val received = store.routeIdsReceivedSince(routeList.fetchedAt, dayType)
        val response = checkNotNull(BusResponse.parse(json, routeList.body))
        return ListedBusRoute.seoulRoutesIn(response).filter {
            it.hasStopTimes
        }.map { it.id }.filter { it !in received }
    }

    private fun requestAndSave(
        dayType: DayType,
        request: () -> BusApiReply,
        save: (String, Instant) -> Unit,
    ): Outcome {
        var lastFailure = ""
        repeat(1 + MAX_RETRIES) { attempt ->
            if (attempt > 0) Thread.sleep(properties.retryDelay)
            if (dayTypeChangedFrom(dayType)) return Outcome.Stopped(CollectStop.DAY_TYPE_CHANGED)
            if (!store.reserveCall(today(), DAILY_CALL_CAP)) return Outcome.Stopped(CollectStop.DAILY_CAP)
            when (val reply = request()) {
                is BusApiReply.Received -> {
                    if (dayTypeChangedFrom(dayType)) return Outcome.Stopped(CollectStop.DAY_TYPE_CHANGED)
                    val response = StoredResponse(reply.body, clock.instant())
                    save(response.body, response.fetchedAt)
                    return Outcome.Saved(response)
                }

                is BusApiReply.QuotaExceeded -> return Outcome.Stopped(CollectStop.QUOTA_EXCEEDED)

                is BusApiReply.KeyRejected -> return Outcome.Stopped(CollectStop.KEY_REJECTED)

                is BusApiReply.Failed -> lastFailure = reply.reason
            }
        }
        return Outcome.Failed(lastFailure)
    }

    private fun notStarted(dayType: DayType, stoppedBy: CollectStop, reason: String?) = CollectReport(
        dayType = dayType,
        stoppedBy = stoppedBy,
        collectionStartedAt = null,
        receivedCount = 0,
        remainingCount = null,
        callsToday = store.callsOn(today()),
        failedRoutes = listOfNotNull(reason?.let { FailedRoute("ROUTE_LIST", it) }),
    )

    private fun dayTypeChangedFrom(dayType: DayType) = dayTypes.resolve(today()) != dayType

    private fun today(): LocalDate = LocalDate.now(clock.withZone(seoulZone))
}
