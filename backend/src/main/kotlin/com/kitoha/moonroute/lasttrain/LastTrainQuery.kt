package com.kitoha.moonroute.lasttrain

import com.kitoha.moonroute.meeting.DayType
import java.time.LocalDate

data class LastTrainQuery(val place: GeoPoint, val home: GeoPoint, val meetDate: LocalDate, val dayType: DayType)
