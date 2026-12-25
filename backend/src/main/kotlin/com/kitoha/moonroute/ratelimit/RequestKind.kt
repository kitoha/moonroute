package com.kitoha.moonroute.ratelimit

enum class RequestKind(val perMinute: Int) {
    CREATE_MEETING(10),
    ADD_PARTICIPANT(30),
    SEARCH_PLACE(120),
    OTHER(300),
    ;

    companion object {
        fun of(method: String, pathPattern: String?): RequestKind = when (method to pathPattern) {
            "POST" to "/api/meetings" -> CREATE_MEETING
            "POST" to "/api/meetings/{code}/participants" -> ADD_PARTICIPANT
            "POST" to "/api/places/search" -> SEARCH_PLACE
            else -> OTHER
        }
    }
}
