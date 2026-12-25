package com.kitoha.moonroute.meeting

import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/internal/expired-meetings")
class ExpiredMeetingController(private val eraser: ExpiredMeetingEraser) {
    @PostMapping("/erase")
    fun erase(): EraseReport = eraser.erase()
}
