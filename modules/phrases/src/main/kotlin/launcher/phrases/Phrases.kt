package launcher.phrases

import launcher.contracts.Blank
import launcher.contracts.Command
import launcher.contracts.Meant
import launcher.contracts.Phrase

/** The fixed phrases: which there are, what fits one of them, and whether a new one is any good. It does nothing by itself. */
class Phrases {

    /** Every phrase there is: the person's own where they [changed] a command, else the ones it came with. */
    fun all(changed: Map<Command, List<Phrase>>): List<Phrase> = Command.entries.flatMap { changed[it] ?: originals(it) }

    fun originals(command: Command): List<Phrase> = ORIGINALS.filter { it.command == command }

    /** What [said] can mean, the likeliest first: the more words of a phrase are fixed, the surer it is. Whether the values make sense is for others to say. */
    fun meanings(said: String, among: List<Phrase>): Sequence<Meant> {
        val words = said.trim().trimEnd('.', '!', '?').replace('’', '\'')
        if (words.length > MOST_LETTERS) return emptySequence()
        return among.sortedByDescending { fixedWords(it.words) }.asSequence().mapNotNull { phrase -> valuesIn(words, phrase.words)?.let { Meant(phrase.command, phrase.fixed + it) } }
    }

    /** What is wrong with [phrase] beside the [others], in words for the person; empty when nothing is. */
    fun wrongWith(phrase: Phrase, others: List<Phrase>): String {
        val parts = partsOf(phrase.words)
        val blanks = parts.filterIsInstance<Part.Gap>().map { it.blank }
        val known = phrase.command.needs + phrase.command.takes
        val same = others.find { shape(it.words) == shape(phrase.words) }
        return when {
            parts.any { it is Part.Unknown } -> "Only these blanks fit here: ${known.joinToString { "[${it.word}]" }.ifEmpty { "none" }}."
            blanks.any { it !in known } -> "Only these blanks fit here: ${known.joinToString { "[${it.word}]" }.ifEmpty { "none" }}."
            fixedWords(phrase.words) == 0 -> "Write at least one word of its own, besides blanks and words like “the”."
            blanks.distinct().size < blanks.size -> "Use each blank only once."
            parts.zipWithNext().any { (one, next) -> one is Part.Gap && next is Part.Gap } -> "Put a word or a comma between the blanks, so that it is clear where one ends."
            same != null -> "“${same.command.title}” already has this phrase."
            else -> (phrase.command.needs - blanks.toSet()).find { phrase.fixed[it].isNullOrBlank() }?.let { "Put in the blank “${it.word}”, or fill in what it always is." }.orEmpty()
        }
    }

    /** What [phrase] comes to when each blank holds its example, except those that are [filled] otherwise. */
    fun example(phrase: Phrase, filled: Map<Blank, String>): Meant = Meant(phrase.command, phrase.fixed + partsOf(phrase.words).filterIsInstance<Part.Gap>().associate { it.blank to (filled[it.blank] ?: it.blank.example) })

    private companion object {
        /** Nobody says a command this long, and trying to fit it would only take time. */
        const val MOST_LETTERS = 500
    }
}
