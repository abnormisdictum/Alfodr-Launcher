package launcher.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import launcher.contracts.Meaning
import launcher.contracts.Problem
import launcher.contracts.Reading
import launcher.contracts.Use
import launcher.contracts.View
import launcher.knowledge.questionFor

/** Has the search model that the person chose read their documents, so that these are found by their meaning. */
class KnowledgeIndex(private val modules: Modules, private val view: MutableStateFlow<View>) {
    private val choices get() = view.value.choices
    private val reader get() = if (choices.serverReads) modules.serverReader else modules.phoneReader

    /** Reads what isn't read yet, and shows how far it is and what keeps it from going on. */
    suspend fun read() {
        val works = modules.knowledge.useAside { it.useAddOn(choices.findsMeaning) }
        if (!choices.findsMeaning) return show(null)
        val model = model()
        val now = modules.knowledge.useAside { it.reading(model.orEmpty()) }
        when {
            !works -> show(now.copy(problem = "The add-on doesn't work on this phone, so documents are found by their words only."))
            model == null -> show(now.copy(problem = if (choices.serverReads) "Choose a search model on your server." else "Choose a search model to download."))
            else -> readWith(model)
        }
    }

    private suspend fun readWith(model: String) {
        try {
            do {
                show(modules.knowledge.useAside { it.reading(model) })
                val more = readSome(model)
            } while (more)
        } catch (problem: Problem) {
            modules.note("The search model can't go on", problem)
            view.update { it.copy(reading = it.reading?.copy(problem = problem.message)) }
        }
    }

    /** Reads a few passages; false when there are none left. */
    private suspend fun readSome(model: String): Boolean {
        val passages = modules.knowledge.useAside { it.unread(model, AT_ONCE) }
        if (passages.isEmpty()) return false
        val meanings = reader.use { it.read(passages.map { passage -> passage.toRead }) }
        modules.knowledge.useAside { knowledge -> passages.zip(meanings).forEach { (passage, numbers) -> knowledge.understand(passage, Meaning(model, numbers)) } }
        return true
    }

    /** What [words] mean to the search model; null when that can't be told now, and then the words themselves have to do. */
    suspend fun meaningOf(words: String): Meaning? {
        val model = model()
        if (model == null || (view.value.reading?.read ?: 0) == 0) return null
        return try {
            Meaning(model, reader.use { it.read(listOf(questionFor(model, words))) }.single())
        } catch (problem: Problem) {
            modules.note("Documents are searched by their words only", problem)
            null
        }
    }

    /** The name of the search model in use. Another file or place makes it another model: their numbers can't be compared. */
    private fun model(): String? =
        if (choices.serverReads) choices.searchModel.ifEmpty { null }?.let { "$it on the server" }
        else modules.store.use { it.kept() }.find { it.use == Use.SEARCH }?.let { "${it.name}, ${it.bytes} bytes" }

    private fun show(reading: Reading?) = view.update { it.copy(reading = reading) }

    private companion object {
        const val AT_ONCE = 8
    }
}
