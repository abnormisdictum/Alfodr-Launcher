package launcher.knowledge

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** A passage that the search model still has to read: [toRead] is how that wants it. */
class Unread internal constructor(internal val number: Long, internal val document: String, internal val title: String, internal val text: String, manner: Manner) {
    val toRead: String = manner.passage(title, text)
}

/** How the search model called [model] wants to read the question [words]. */
fun questionFor(model: String, words: String): String = mannerOf(model).question(words)

/**
 * How a search model was trained to read questions and passages, and from which distance on a passage
 * is too [far] from a question to have to do with it. The distances were measured with these models
 * on household papers. Other models get the plain texts, and everything counts as near.
 */
internal enum class Manner(val mark: String, val far: Double, val question: (String) -> String = { it }, val passage: (String, String) -> String = { title, text -> "$title\n$text" }) {
    GRANITE("granite-embedding-97m", 0.24),
    QWEN("qwen3-embedding", 0.72, { "Instruct: Given a web search query, retrieve relevant passages that answer the query\nQuery:$it" }),
    GEMMA("embeddinggemma", 0.75, { "task: search result | query: $it" }, { title, text -> "title: $title | text: $text" }),
    OTHER("", 3.0),
}

/** The first manner whose mark is in the name [model], whatever stands between its words. */
internal fun mannerOf(model: String): Manner = model.lowercase().replace(Regex("[^a-z0-9]+"), "-").let { name -> Manner.entries.first { it.mark in name } }

/** [numbers] as the add-on keeps them. */
internal fun bytes(numbers: FloatArray): ByteArray = ByteBuffer.allocate(numbers.size * Float.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN).apply { asFloatBuffer().put(numbers) }.array()

/** One order from several [lists]: what is far up in any of them comes first, and what is in more than one even more so (reciprocal rank fusion). */
internal fun together(vararg lists: List<Long>): List<Long> =
    lists.flatMap { it.withIndex() }.groupBy({ it.value }) { 1.0 / (EVENNESS + it.index) }.entries.sortedByDescending { it.value.sum() }.map { it.key }

/** The usual number for it: the higher, the less a first place counts over a second. */
private const val EVENNESS = 60
