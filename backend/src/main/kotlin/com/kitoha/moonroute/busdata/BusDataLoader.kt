package com.kitoha.moonroute.busdata

import com.kitoha.moonroute.meeting.DayType
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.time.LocalDate

private const val MAX_EXCLUDED_RATIO = 0.05
private const val MIN_REMAINING_RATIO = 0.8

@Service
class BusDataLoader(
    private val raw: BusRawStore,
    private val timetables: BusTimetableStore,
    private val lock: BusDataLock,
    private val json: JsonMapper,
    private val clock: Clock,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private data class Collection(
        val dayType: DayType,
        val routes: List<ListedBusRoute>,
        val receivedIds: Set<String>,
        val startedOn: LocalDate,
    ) {
        val daytimeRoutes = routes.filter { it.hasStopTimes }
        val receivedRoutes = daytimeRoutes.filter { it.id in receivedIds }
        val missingCount = daytimeRoutes.size - receivedRoutes.size

        fun isTooIncomplete(allowMissing: Boolean) = missingCount > 0 && (!allowMissing || receivedRoutes.isEmpty())
    }

    private data class ParsedDay(
        val dayType: DayType,
        val stopsByRoute: Map<String, List<BusRouteStop>>,
        val excluded: List<ExcludedRoute>,
        val missingCount: Int,
    )

    fun load(allowMissing: Boolean = false): LoadReport = lock.withLock {
        loadLocked(allowMissing).also {
            if (it.loaded) {
                log.info("버스 적재: {}", it.days.map { day -> "${day.dayType} ${day.routeCount}개" })
            } else {
                log.warn("버스 적재하지 않음: {}", it.problems)
            }
        }
    }

    private fun loadLocked(allowMissing: Boolean): LoadReport {
        val collections = DayType.entries.mapNotNull(::collectionOf)
        val collectionProblems = problemsOf(collections, allowMissing)
        if (collectionProblems.isNotEmpty()) return LoadReport(false, collectionProblems, emptyList(), 0)

        val days = collections.map(::parse)
        val routes = collections.flatMap { it.routes }.distinctBy { it.id }
        val previousCounts = timetables.activeRouteCounts()
        val problems =
            days.flatMap { problemsOf(it, previousCounts[it.dayType]) } +
                (previousCounts.keys - days.map { it.dayType }.toSet()).map { "이전 버전에 있던 요일이 없음: $it" }
        if (problems.isEmpty()) {
            val timetable =
                BusTimetable(
                    baseDate = collections.maxOf { it.startedOn },
                    routes = routesInUse(routes, days),
                    stopsByDay = days.associate { it.dayType to it.stopsByRoute },
                )
            timetables.activate(timetable, clock.instant())
        }
        return LoadReport(problems.isEmpty(), problems, days.map(::summaryOf), routes.count { !it.hasStopTimes })
    }

    private fun collectionOf(dayType: DayType): Collection? {
        val routeList = raw.routeList(dayType) ?: return null
        return Collection(
            dayType = dayType,
            routes = ListedBusRoute.seoulRoutesIn(responseOf(routeList)),
            receivedIds = raw.routeIdsReceivedSince(routeList.fetchedAt, dayType),
            startedOn = LocalDate.ofInstant(routeList.fetchedAt, seoulZone),
        )
    }

    private fun problemsOf(collections: List<Collection>, allowMissing: Boolean): List<String> {
        if (collections.isEmpty()) return listOf("받은 원본이 없음")
        return collections.filter { it.daytimeRoutes.isEmpty() }.map { "노선 목록에 서울 노선이 없음: ${it.dayType}" } +
            collections.filter { it.isTooIncomplete(allowMissing) }.map { "덜 받은 노선: ${it.dayType} ${it.missingCount}개" }
    }

    private fun parse(collection: Collection): ParsedDay {
        val stopsByRoute = linkedMapOf<String, List<BusRouteStop>>()
        val excluded = mutableListOf<ExcludedRoute>()
        collection.receivedRoutes.forEach { route ->
            val response = responseOf(checkNotNull(raw.routeStops(route.id, collection.dayType)))
            when (val stops = BusRouteStops.read(route, response)) {
                is BusRouteStops.Usable -> stopsByRoute[route.id] = stops.stops
                is BusRouteStops.Excluded -> excluded += ExcludedRoute(route.id, route.name, stops.reason)
            }
        }
        return ParsedDay(collection.dayType, stopsByRoute, excluded, collection.missingCount)
    }

    private fun problemsOf(day: ParsedDay, previousCount: Int?): List<String> {
        val usable = day.stopsByRoute.size
        val total = usable + day.excluded.size
        return listOfNotNull(
            "제외한 노선이 너무 많음: ${day.dayType} ${day.excluded.size}/$total"
                .takeIf { day.excluded.size > total * MAX_EXCLUDED_RATIO },
            "이전 버전보다 노선이 크게 줄어듦: ${day.dayType} $previousCount → $usable"
                .takeIf { previousCount != null && usable < previousCount * MIN_REMAINING_RATIO },
        )
    }

    private fun routesInUse(routes: List<ListedBusRoute>, days: List<ParsedDay>): List<ListedBusRoute> {
        val usableIds = days.flatMap { it.stopsByRoute.keys }.toSet()
        return routes.filter { !it.hasStopTimes || it.id in usableIds }
    }

    private fun summaryOf(day: ParsedDay) = LoadedDay(
        dayType = day.dayType,
        routeCount = day.stopsByRoute.size,
        missingRouteCount = day.missingCount,
        stopsWithoutLastDeparture = day.stopsByRoute.values.sumOf { stops ->
            stops.count { it.lastDepartureSec == null }
        },
        excludedRoutes = day.excluded,
    )

    private fun responseOf(stored: StoredResponse): BusResponse =
        checkNotNull(BusResponse.parse(json, stored.body)) { "Stored bus response is not a JSON object" }
}
