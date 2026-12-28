package launcher.phrases

import launcher.contracts.Blank

/** One part of a phrase. */
internal sealed interface Part {
    data class Word(val text: String) : Part

    /** A word that makes no difference, such as "the". */
    data class Small(val text: String) : Part
    data class Gap(val blank: Blank) : Part
    data object Pause : Part

    /** Something in brackets that is no blank. */
    data object Unknown : Part
}

private val PART = Regex("\\[([^\\]]*)]|[\\p{L}\\p{N}']+|[,:\\[\\]]")
private val SMALL_WORDS = setOf("please", "the", "a", "an", "my")
private const val SMALL = "(?:(?:please|the|a|an|my)\\s+)*"
private const val SPACE = "[\\s,-]+"

/** What people put around a short command such as "that's all". */
private const val BEFORE = "(?:(?:ok|okay|no|great|thanks|thank you)$SPACE)*"
private const val AFTER = "(?:$SPACE(?:for now|for today|thanks|thank you|please))*"

internal fun partsOf(words: String): List<Part> = PART.findAll(words.replace('’', '\'')).map { found ->
    val text = found.value.lowercase()
    when {
        text.startsWith("[") || text == "]" -> Blank.entries.find { it.word == found.groupValues[1].trim().lowercase() }?.let(Part::Gap) ?: Part.Unknown
        text == "," || text == ":" -> Part.Pause
        text in SMALL_WORDS -> Part.Small(text)
        else -> Part.Word(text)
    }
}.toList()

internal fun fixedWords(words: String): Int = partsOf(words).count { it is Part.Word }

/** What tells one phrase from another. */
internal fun shape(words: String): List<Part> = partsOf(words).filter { it !is Part.Small }

/** What the blanks of [phrase] hold in [said], or null when that doesn't fit it. */
internal fun valuesIn(said: String, phrase: String): Map<Blank, String>? {
    val parts = partsOf(phrase)
    val found = patternFor(parts).matchEntire(said) ?: return null
    return parts.filterIsInstance<Part.Gap>().mapIndexed { index, gap -> gap.blank to found.groupValues[index + 1].trim() }.toMap()
}

private fun patternFor(parts: List<Part>): Regex {
    val pattern = StringBuilder()
    var joined = true
    parts.forEachIndexed { index, part ->
        if (part is Part.Pause) { pattern.append("\\s*[,:]\\s*"); joined = true; return@forEachIndexed }
        // A small word only matters before a blank, as it would end up in there. Elsewhere there can always be one.
        val beforeBlank = part is Part.Small && parts.getOrNull(index + 1) is Part.Gap
        if (part is Part.Small && !beforeBlank) return@forEachIndexed
        if (!joined) pattern.append(SPACE)
        joined = beforeBlank
        pattern.append(when (part) { is Part.Word -> SMALL + Regex.escape(part.text); is Part.Gap -> if (part.blank == Blank.LANGUAGE) "(\\p{L}+)" else "(.+?)"; else -> SMALL })
    }
    val short = parts.none { it is Part.Gap }
    return Regex(if (short) "$BEFORE$pattern$AFTER" else "$pattern", RegexOption.IGNORE_CASE)
}
