package com.kitoha.moonroute.meeting

import org.springframework.stereotype.Component
import java.security.SecureRandom

private const val LINK_CODE_LENGTH = 8
private const val LINK_CODE_CHARACTERS = "abcdefghijklmnopqrstuvwxyz0123456789"

@Component
class LinkCodeGenerator {
    private val random = SecureRandom()

    fun generate(): String = String(
        CharArray(LINK_CODE_LENGTH) { LINK_CODE_CHARACTERS[random.nextInt(LINK_CODE_CHARACTERS.length)] },
    )
}

fun isLinkCode(text: String): Boolean = text.length == LINK_CODE_LENGTH && text.all { it in LINK_CODE_CHARACTERS }
