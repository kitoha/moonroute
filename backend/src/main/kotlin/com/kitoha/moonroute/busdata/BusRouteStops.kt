package com.kitoha.moonroute.busdata

import tools.jackson.databind.JsonNode

private const val SECONDS_PER_DAY = 86_400
private const val SERVICE_DAY_MIXUP_SEC = 12 * 3_600
internal const val SERVICE_DAY_START_HOUR = 4
private val stopClock = Regex("(\\d{2}):(\\d{2})")
private val routeClock = Regex("\\d{8}(\\d{2})(\\d{2})(\\d{2})")
private val koreanLatitudes = 33.0..39.0
private val koreanLongitudes = 124.0..132.0

data class BusStopLocation(val id: Long, val arsId: String, val name: String, val lat: Double, val lng: Double)

data class BusRouteStop(val seq: Int, val stop: BusStopLocation, val lastDepartureSec: Int?)

sealed interface BusRouteStops {
    data class Usable(val stops: List<BusRouteStop>) : BusRouteStops

    data class Excluded(val reason: String) : BusRouteStops

    companion object {
        fun read(route: ListedBusRoute, response: BusResponse): BusRouteStops {
            if (response.isNoData) return Excluded("정류장 정보가 없음")
            val boardable = response.items.filter { it.textOf("arsId").isNotEmpty() }
            val stops = boardable.mapNotNull { stopOrNull(it, route) }
            if (stops.size != boardable.size) return Excluded("읽을 수 없는 정류장이 있음")
            if (stops.size < 2) return Excluded("탈 수 있는 정류장이 부족함")
            if (!stops.map { it.seq }.isStrictlyIncreasing()) return Excluded("정류장 순서가 어긋남")
            val corrected = listOf(withRouteDeparture(stops, route)) + stops.drop(1)
            if (corrected.mapNotNull { it.lastDepartureSec }.mixesServiceDays()) {
                return Excluded("새벽 운행이라 막차 날짜가 섞임")
            }
            if (corrected.all { it.lastDepartureSec == null }) return Excluded("막차 시각이 없음")
            return Usable(corrected)
        }

        private fun stopOrNull(item: JsonNode, route: ListedBusRoute): BusRouteStop? {
            val location =
                BusStopLocation(
                    id = item.textOf("station").toLongOrNull() ?: return null,
                    arsId = item.textOf("arsId"),
                    name = item.textOf("stationNm"),
                    lat = item.textOf("gpsY").toDoubleOrNull()?.takeIf { it in koreanLatitudes } ?: return null,
                    lng = item.textOf("gpsX").toDoubleOrNull()?.takeIf { it in koreanLongitudes } ?: return null,
                )
            val seq = item.textOf("seq").toIntOrNull() ?: return null
            return BusRouteStop(seq, location, stopClock.matchEntire(item.textOf("lastTm"))?.toServiceDaySec(route))
        }

        private fun withRouteDeparture(stops: List<BusRouteStop>, route: ListedBusRoute): BusRouteStop {
            val following = stops.drop(1).mapNotNull { it.lastDepartureSec }
            val next = following.firstOrNull()
            val isOutOfOrder = following.zipWithNext().any { (earlier, later) -> earlier > later }
            val fromOrigin = routeClock.matchEntire(route.lastDepartureFromOrigin)?.toServiceDaySec(route)
            return stops.first().copy(
                lastDepartureSec = fromOrigin?.takeIf {
                    isOutOfOrder || next == null || it <= next
                },
            )
        }

        private fun MatchResult.toServiceDaySec(route: ListedBusRoute): Int? {
            val parts = groupValues.drop(1).map { it.toInt() }
            val (hour, minute) = parts
            val second = parts.getOrElse(2) { 0 }
            if (hour > 23 || minute > 59 || second > 59) return null
            val sec = hour * 3_600 + minute * 60 + second
            return if (hour < SERVICE_DAY_START_HOUR && !route.endsBeforeServiceDayStart) sec + SECONDS_PER_DAY else sec
        }

        private fun List<Int>.isStrictlyIncreasing() = zipWithNext().all { (earlier, later) -> earlier < later }

        private fun List<Int>.mixesServiceDays() =
            zipWithNext().any { (earlier, later) -> earlier - later >= SERVICE_DAY_MIXUP_SEC }
    }
}
