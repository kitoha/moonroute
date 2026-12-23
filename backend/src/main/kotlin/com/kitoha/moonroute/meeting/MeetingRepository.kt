package com.kitoha.moonroute.meeting

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface MeetingRepository : JpaRepository<Meeting, UUID> {
    fun findByCode(code: String): Meeting?
}
