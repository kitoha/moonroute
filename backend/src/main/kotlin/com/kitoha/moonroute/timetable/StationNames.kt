package com.kitoha.moonroute.timetable

object StationNames {
    private val parenthesized = Regex("\\(.*")
    private val whitespace = Regex("\\s")

    private val fullNamesByAbbreviation =
        mapOf(
            "강남구" to "강남구청",
            "경광주" to "경기광주",
            "남동인" to "남동인더스파크",
            "대모산" to "대모산입구",
            "도예촌" to "신둔도예촌",
            "로데오" to "압구정로데오",
            "매탄권" to "매탄권선",
            "부천종" to "부천종합운동장",
            "세종릉" to "세종대왕릉",
            "센럴파크" to "센트럴파크",
            "소래포" to "소래포구",
            "수원시" to "수원시청",
            "시흥능" to "시흥능곡",
            "시흥대" to "시흥대야",
            "시흥청" to "시흥시청",
            "신길온" to "능길",
            "신길온천" to "능길",
            "신김포" to "김포공항",
            "신소사" to "소사",
            "신수원" to "수원",
            "신신천" to "신천",
            "신신현" to "신현",
            "신이매" to "이매",
            "신인천" to "인천",
            "신초지" to "초지",
            "신판교" to "판교",
            "인천논" to "인천논현",
            "평내호" to "평내호평",
        )

    private val sharedTransferNames = mapOf("총신대입구" to "이수")

    fun normalize(rawName: String): String {
        val cleaned = rawName.replace(parenthesized, "").replace(whitespace, "")
        val withoutSuffix = if (cleaned.length > 1) cleaned.removeSuffix("역") else cleaned
        return fullNamesByAbbreviation[withoutSuffix] ?: withoutSuffix
    }

    fun onLine(line: MetroLine, stationName: String): String =
        if (line == MetroLine.LINE_7) transferName(stationName) else stationName

    fun transferName(stationName: String): String = sharedTransferNames[stationName] ?: stationName
}
