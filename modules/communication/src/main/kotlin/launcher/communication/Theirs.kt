package launcher.communication

private val WORD = Regex("[\\p{L}\\p{N}]+")

/**
 * What the person said in [heard], a recording from when the launcher was saying its [own] words. It is null unless more
 * than half of the words are new, or it is [sure] that the person talks. Own words before the person's are left out
 * when there are at least two in a row: one alone may well be the person's.
 */
fun theirs(heard: String, own: String, sure: Boolean = false): String? {
    if (own.isBlank()) return heard
    val spoken = WORD.findAll(own.lowercase()).map { it.value }.toList()
    val words = WORD.findAll(heard).toList()
    val foreign = words.count { it.value.lowercase() !in spoken }
    if (foreign == 0 || !sure && foreign * 2 <= words.size) return null
    val first = ownAtStart(words.map { it.value.lowercase() }, spoken)
    return heard.substring(words[first].range.first)
}

/** How many of [words] at the start are said in the same order in [spoken], in runs of two or more. */
private fun ownAtStart(words: List<String>, spoken: List<String>): Int {
    var at = 0
    while (true) at += longestRun(words.drop(at), spoken).takeIf { it >= 2 } ?: return at
}

/** How many of the first [words] stand together somewhere in [spoken]. */
private fun longestRun(words: List<String>, spoken: List<String>): Int =
    spoken.indices.maxOfOrNull { start -> words.zip(spoken.drop(start)).takeWhile { (one, other) -> alike(one, other) }.size } ?: 0

/** Names are often misheard: "Okafur" for "Okafor". */
private fun alike(one: String, other: String): Boolean = one == other || one.length > 2 && one.take(2) == other.take(2)
