package com.kitoha.moonroute.meeting

import org.springframework.data.jpa.repository.JpaRepository
import java.time.LocalDate

interface HolidayRepository : JpaRepository<Holiday, LocalDate>
