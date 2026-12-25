package com.kitoha.moonroute.busdata

import tools.jackson.databind.JsonNode

private const val DATE_LENGTH = 8
private val sourceRouteId = Regex("\\d{1,20}")

data class ListedBusRoute(
    val id: String,
    val name: String,
    val type: BusRouteType,
    val headwayMin: Int?,
    val lastDepartureFromOrigin: String,
    val endsBeforeServiceDayStart: Boolean = false,
) {
    val hasStopTimes: Boolean get() = type != BusRouteType.NIGHT

    companion object {
        fun seoulRoutesIn(routeList: BusResponse): List<ListedBusRoute> = routeList.items
            .mapNotNull(::seoulRouteOrNull)
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.type == BusRouteType.VILLAGE }, { it.id }))

        private fun endsBeforeServiceDayStart(item: JsonNode): Boolean {
            val first = item.textOf("firstBusTm")
            val last = item.textOf("lastBusTm")
            val lastHour = last.drop(DATE_LENGTH).take(2).toIntOrNull() ?: return false
            return lastHour < SERVICE_DAY_START_HOUR && first.take(DATE_LENGTH) == last.take(DATE_LENGTH)
        }

        private fun seoulRouteOrNull(item: JsonNode): ListedBusRoute? {
            val id = item.textOf("busRouteId").takeIf(sourceRouteId::matches) ?: return null
            val type = BusRouteType.ofSourceCode(item.textOf("routeType")) ?: return null
            return ListedBusRoute(
                id = id,
                name = item.textOf("busRouteNm"),
                type = type,
                headwayMin = item.textOf("term").toIntOrNull()?.takeIf { it > 0 },
                lastDepartureFromOrigin = item.textOf("lastBusTm"),
                endsBeforeServiceDayStart = endsBeforeServiceDayStart(item),
            )
        }
    }
}

internal fun JsonNode.textOf(field: String): String = path(field).asString("").trim()
