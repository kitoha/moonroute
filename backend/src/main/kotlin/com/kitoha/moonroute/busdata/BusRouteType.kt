package com.kitoha.moonroute.busdata

enum class BusRouteType(val sourceCode: String) {
    VILLAGE("2"),
    TRUNK("3"),
    BRANCH("4"),
    CIRCULAR("5"),
    WIDE_AREA("6"),
    NIGHT("15"),
    ;

    companion object {
        fun ofSourceCode(code: String): BusRouteType? = entries.find { it.sourceCode == code }
    }
}
