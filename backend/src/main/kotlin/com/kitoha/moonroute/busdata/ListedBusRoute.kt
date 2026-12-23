package com.kitoha.moonroute.busdata

import tools.jackson.databind.JsonNode

private val sourceRouteId = Regex("\\d{1,20}")

data class ListedBusRoute(
    val id: String,
    val name: String,
    val type: BusRouteType,
    val headwayMin: Int?,
    val lastDepartureFromOrigin: String,
) {
    val hasStopTimes: Boolean get() = type != BusRouteType.NIGHT

    companion object {
        fun seoulRoutesIn(routeList: BusResponse): List<ListedBusRoute> = routeList.items
            .mapNotNull(::seoulRouteOrNull)
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.type == BusRouteType.VILLAGE }, { it.id }))

        private fun seoulRouteOrNull(item: JsonNode): ListedBusRoute? {
            val id = item.textOf("busRouteId").takeIf(sourceRouteId::matches) ?: return null
            val type = BusRouteType.ofSourceCode(item.textOf("routeType")) ?: return null
            return ListedBusRoute(
                id = id,
                name = item.textOf("busRouteNm"),
                type = type,
                headwayMin = item.textOf("term").toIntOrNull()?.takeIf { it > 0 },
                lastDepartureFromOrigin = item.textOf("lastBusTm"),
            )
        }
    }
}

internal fun JsonNode.textOf(field: String): String = path(field).asString("").trim()
