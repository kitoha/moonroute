package com.kitoha.moonroute.meeting

import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/meetings")
class MeetingController(private val meetings: MeetingService) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create(@Valid @RequestBody request: CreateMeetingRequest): CreateMeetingResponse = meetings.create(request)

    @GetMapping("/{code}")
    fun find(@PathVariable code: String): MeetingResponse = meetings.find(code)

    @PostMapping("/{code}/timetable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun loadTimetable(@PathVariable code: String) = meetings.loadTimetable(code)

    @PatchMapping("/{code}")
    fun update(
        @PathVariable code: String,
        @RequestHeader("X-Owner-Token", required = false) ownerToken: String?,
        @Valid @RequestBody request: UpdateMeetingRequest,
    ): MeetingResponse = meetings.update(code, ownerToken, request)

    @DeleteMapping("/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(@PathVariable code: String, @RequestHeader("X-Owner-Token", required = false) ownerToken: String?) =
        meetings.delete(code, ownerToken)
}
