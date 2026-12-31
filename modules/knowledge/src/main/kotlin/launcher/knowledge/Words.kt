package launcher.knowledge

/** [text] in pieces that an AI can read one by one, each about [LETTERS] long at most. A piece ends with a line, and after a paragraph if it can. */
internal fun passagesOf(text: String): List<String> {
    val passages = mutableListOf(StringBuilder())
    var paragraphEnded = false
    for (line in text.lineSequence().flatMap(::cut)) {
        val last = passages.last()
        if (last.length + line.length > LETTERS || paragraphEnded && last.length > LETTERS / 2) passages += StringBuilder(line) else last.append('\n').append(line)
        paragraphEnded = line.isBlank()
    }
    return passages.map { it.trim().toString() }.filter(String::isNotEmpty)
}

/** A long [line] in parts of [LETTERS] at most, between two words if there is a gap. */
private fun cut(line: String): List<String> {
    val parts = mutableListOf<String>()
    var left = line
    while (left.length > LETTERS) {
        val gap = left.lastIndexOf(' ', LETTERS)
        // Without a gap, a sign that takes two places must stay whole.
        val end = if (gap > 0) gap else if (left[LETTERS - 1].isHighSurrogate()) LETTERS - 1 else LETTERS
        parts += left.take(end)
        left = left.drop(end)
    }
    return parts + left
}

/** What the text search is asked for [words]: passages with any of them, but not only small words such as "the". Empty when there is no word at all. */
internal fun queryFor(words: String): String {
    val all = words.lowercase().split(BETWEEN_WORDS).filter(String::isNotEmpty).distinct()
    return all.filter { it !in SMALL }.ifEmpty { all }.take(MOST_WORDS).joinToString(" OR ") { "\"$it\"" }
}

private const val LETTERS = 1_000
private const val MOST_WORDS = 32
private val BETWEEN_WORDS = Regex("[^\\p{L}\\p{M}\\p{N}]+")
private val SMALL = "a an and any are at be been by can could did do does for from had has have he her his how i in is it its me my of on or our she should so that the their them there they this to up us was we were what when where which who why will with would you your".split(' ').toSet()
