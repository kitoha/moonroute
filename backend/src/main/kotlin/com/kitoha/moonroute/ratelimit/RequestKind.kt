package com.kitoha.moonroute.ratelimit

enum class RequestKind(val perMinute: Int, val isSharedAcrossServers: Boolean = false) {
    CREATE_MEETING(10, isSharedAcrossServers = true),
    ADD_PARTICIPANT(30, isSharedAcrossServers = true),
    SEARCH_PLACE(120),
    OTHER(300),
    ;

    fun limitFor(client: ClientNetwork): Int = perMinute * client.limitMultiplier

    companion object {
        fun of(method: String, pathPattern: String?): RequestKind = when (method to pathPattern) {
            "POST" to "/api/meetings" -> CREATE_MEETING
            "POST" to "/api/meetings/{code}/participants" -> ADD_PARTICIPANT
            "PATCH" to "/api/meetings/{code}/participants/{id}" -> ADD_PARTICIPANT
            "POST" to "/api/places/search" -> SEARCH_PLACE
            else -> OTHER
        }
    }
}
