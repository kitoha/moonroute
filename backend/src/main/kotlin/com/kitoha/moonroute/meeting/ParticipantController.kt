package com.kitoha.moonroute.meeting

import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/meetings/{code}/participants")
class ParticipantController(private val participants: ParticipantService) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun add(@PathVariable code: String, @Valid @RequestBody request: AddParticipantRequest): AddParticipantResponse =
        participants.add(code, request)

    @PatchMapping("/{id}")
    fun update(
        @PathVariable code: String,
        @PathVariable id: UUID,
        @RequestHeader("X-Edit-Token", required = false) editToken: String?,
        @Valid @RequestBody request: UpdateParticipantRequest,
    ): ParticipantResponse = participants.update(code, id, editToken, request)

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(
        @PathVariable code: String,
        @PathVariable id: UUID,
        @RequestHeader("X-Edit-Token", required = false) editToken: String?,
        @RequestHeader("X-Owner-Token", required = false) ownerToken: String?,
    ) = participants.delete(code, id, editToken, ownerToken)
}
