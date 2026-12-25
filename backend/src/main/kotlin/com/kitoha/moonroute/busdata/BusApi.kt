package com.kitoha.moonroute.busdata

interface BusApi {
    fun routeList(): BusApiReply

    fun routeStops(routeId: String): BusApiReply
}

sealed interface BusApiReply {
    class Received(val body: String) : BusApiReply

    data object QuotaExceeded : BusApiReply

    data object KeyRejected : BusApiReply

    data class Failed(val reason: String) : BusApiReply
}
