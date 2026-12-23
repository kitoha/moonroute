package com.kitoha.moonroute.busdata

import com.kitoha.moonroute.meeting.DayType
import org.springframework.stereotype.Service
import tools.jackson.databind.json.JsonMapper
import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.LocalDate

private const val MIN_REMAINING_ROUTES = 0.8

data class SectionLoadReport(val baseDate: LocalDate, val routeCount: Int, val sectionCount: Int)

@Service
class BusSectionTimeLoader(
    private val raw: BusRawStore,
    private val store: BusSectionTimeStore,
    private val json: JsonMapper,
    private val clock: Clock,
) {
    fun load(file: Path): SectionLoadReport {
        val routeIds = daytimeRouteIds()
        check(routeIds.isNotEmpty()) { "받은 버스 노선 목록이 없어 서울 노선을 가려낼 수 없음" }
        val times =
            Files.newBufferedReader(file, Charset.forName("MS949")).use {
                BusSectionTimeReader.read(it.lineSequence(), routeIds)
            }
        val routeCount = times.sections.distinctBy { it.routeId }.size
        val previousCount = store.activeRouteCount()
        check(routeCount >= previousCount * MIN_REMAINING_ROUTES) {
            "이전 버전보다 노선이 크게 줄어듦: $previousCount → $routeCount"
        }
        store.activate(times, clock.instant())
        return SectionLoadReport(times.baseDate, routeCount, times.sections.size)
    }

    private fun daytimeRouteIds(): Set<String> = DayType.entries
        .mapNotNull(raw::routeList)
        .flatMap { ListedBusRoute.seoulRoutesIn(checkNotNull(BusResponse.parse(json, it.body))) }
        .filter { it.hasStopTimes }
        .map { it.id }
        .toSet()
}
