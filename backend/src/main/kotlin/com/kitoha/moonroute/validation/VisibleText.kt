package com.kitoha.moonroute.validation

import jakarta.validation.Constraint
import jakarta.validation.ConstraintValidator
import jakarta.validation.ConstraintValidatorContext
import jakarta.validation.Payload
import kotlin.reflect.KClass

private const val EMOJI = """\p{IsExtended_Pictographic}"""
private const val EMOJI_STYLES = """\x{FE0F}\x{1F3FB}-\x{1F3FF}"""
private const val BLACK_FLAG = """\x{1F3F4}"""
private const val REGION_TAGS = """[\x{E0030}-\x{E0039}\x{E0061}-\x{E007A}]{2,6}\x{E007F}"""
private const val HANGUL_FILLERS = """\x{115F}\x{1160}\x{3164}\x{FFA0}"""
private const val BLANK_BRAILLE = """\x{2800}"""

private val joinedEmoji = Regex("([$EMOJI$EMOJI_STYLES])\\x{200D}(?=$EMOJI)")
private val regionalFlag = Regex("$BLACK_FLAG$REGION_TAGS")
private val hiddenCharacter = Regex("""[\p{Cc}\p{Cf}\p{Cs}\p{Zl}\p{Zp}$HANGUL_FILLERS$BLANK_BRAILLE]""")
private val visibleCharacter = Regex("""[^\p{Z}\p{M}]""")

fun isVisibleText(text: String): Boolean {
    val withoutEmojiSequences = text.replace(joinedEmoji, "$1").replace(regionalFlag, "🏴")
    return !hiddenCharacter.containsMatchIn(withoutEmojiSequences) &&
        visibleCharacter.containsMatchIn(withoutEmojiSequences)
}

@Target(AnnotationTarget.FIELD)
@Constraint(validatedBy = [VisibleTextValidator::class])
annotation class VisibleText(
    val message: String = "must contain visible text without hidden characters",
    val groups: Array<KClass<*>> = [],
    val payload: Array<KClass<out Payload>> = [],
)

class VisibleTextValidator : ConstraintValidator<VisibleText, String> {
    override fun isValid(value: String?, context: ConstraintValidatorContext): Boolean =
        value == null || isVisibleText(value)
}
