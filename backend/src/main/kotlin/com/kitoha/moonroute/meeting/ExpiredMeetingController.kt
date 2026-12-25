package com.kitoha.moonroute.meeting

import com.kitoha.moonroute.ratelimit.SharedRequestCounter
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/internal/expired-meetings")
class ExpiredMeetingController(
    private val eraser: ExpiredMeetingEraser,
    private val requestCounter: SharedRequestCounter,
) {
    @PostMapping("/erase")
    fun erase(): EraseReport {
        requestCounter.erasePastMinutes()
        return eraser.erase()
    }
}
