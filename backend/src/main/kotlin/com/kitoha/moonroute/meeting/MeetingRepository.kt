package com.kitoha.moonroute.meeting

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface MeetingRepository : JpaRepository<Meeting, UUID> {
    fun findByCode(code: String): Meeting?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Meeting m where m.code = :code")
    fun findLockedByCode(code: String): Meeting?
}
