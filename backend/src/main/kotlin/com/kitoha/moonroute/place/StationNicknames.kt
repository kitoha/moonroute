package com.kitoha.moonroute.place

import com.kitoha.moonroute.timetable.StationNames

object StationNicknames {
    private val stationNamesByNickname =
        mapOf(
            "419민주묘지" to "4.19민주묘지",
            "DMC" to "디지털미디어시티",
            "고터" to "고속터미널",
            "당고개" to "불암산",
            "동역사" to "동대문역사문화공원",
            "디엠시" to "디지털미디어시티",
            "뚝섬유원지" to "자양",
            "설입" to "서울대입구",
        )

    fun toStationName(query: String): String {
        val name = StationNames.normalize(query)
        return stationNamesByNickname[name.uppercase()] ?: name
    }
}
