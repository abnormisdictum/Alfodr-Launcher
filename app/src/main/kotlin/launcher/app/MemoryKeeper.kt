package launcher.app

import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import launcher.contracts.Agent
import launcher.contracts.MEMORY
import launcher.contracts.Note
import launcher.contracts.Problem
import launcher.contracts.Source
import launcher.contracts.View
import launcher.contracts.offFor

/** Takes care of what the agents remember, and keeps the server's memory the same if the person wants that. [aside] does work while the launcher goes on. */
class MemoryKeeper(private val modules: Modules, private val phone: Phone, private val upkeep: Upkeep, private val view: MutableStateFlow<View>, private val aside: (suspend () -> Unit) -> Unit) {
    private val syncing = Mutex()
    private var triedAt = 0L

    fun show() {
        val notes = modules.memory.use { it.notes() }.sortedByDescending(Note::at)
        view.update { it.copy(notes = notes) }
    }

    /** What [agent] knows about the person, one thing a line and [most] letters at most: the latest count. A memory that can't be read is no reason not to answer. */
    fun knownTo(agent: Agent, most: Int = Int.MAX_VALUE): String {
        if (MEMORY in choices().offFor(agent)) return ""
        val notes = try { modules.memory.use { it.notes() } } catch (unreadable: Problem) { modules.note("The memory can't be used", unreadable); emptyList() }
        var letters = 0
        return notes.filter { it.onlyFor.isEmpty() || it.onlyFor == agent.id }.map { "- ${it.text}" }.takeLastWhile { letters += it.length + 1; letters <= most }.joinToString("\n")
    }

    /** An agent learned [text]. The person sees that, and can change it or take it back. */
    fun learn(text: String, asked: Boolean) {
        val note = modules.memory.use { it.learn(text, if (asked) Source.ASKED else Source.CHAT, System.currentTimeMillis()) }
        view.update { it.copy(learned = note) }
        changed()
    }

    /** Shows [note] to change it, or an empty one. */
    fun open(note: Note?) = view.update { it.copy(note = note ?: Note(UUID.randomUUID().toString(), "", System.currentTimeMillis(), Source.WRITTEN), notice = "", learned = null) }

    fun keep(note: Note) {
        modules.memory.use { it.keep(note) }
        changed()
    }

    fun forget(note: Note) {
        modules.memory.use { it.forget(note) }
        changed()
    }

    fun clear() {
        modules.memory.use { it.clear() }
        changed()
    }

    /** Writes it all into a file of the person's; false when they chose none. */
    suspend fun export(): Boolean {
        val file = phone.newFile("memory.txt") ?: return false
        val text = modules.memory.use { it.notes() }.joinToString("\n") { "- ${it.text}" }
        modules.files.use { it.save(text, file) }
        return true
    }

    /** From now on, the server's memory is the same as the phone's, or is left alone. The first time, both are put together. */
    suspend fun share(on: Boolean) {
        if (on) modules.memory.use { it.startOver() }
        upkeep.choose { it.copy(syncsMemory = on) }
        if (on) sync()
    }

    /** Does now and then what the server is needed for. Without it, that waits for the next time. */
    suspend fun refresh() {
        val now = System.currentTimeMillis()
        if (now - triedAt < REFRESH_MS || !needsServer()) return
        triedAt = now
        quietly()
    }

    private fun changed() {
        view.update { now -> if (now.learned == null) now else now.copy(learned = modules.memory.use { it.notes() }.find { it == now.learned }) }
        show()
        if (choices().syncsMemory) aside(::quietly)
    }

    private suspend fun quietly() = try { sync() } catch (away: Problem) { if (!away.unreachable) throw away else Unit }

    private fun needsServer() = choices().server != null && (choices().syncsMemory || modules.memory.use { it.waitsForServer() })

    private suspend fun sync() = syncing.withLock {
        if (!needsServer()) return@withLock
        val project = upkeep.project()
        val theirs = modules.library.use { it.memory(project) }
        if (choices().syncsMemory) {
            val whole = modules.memory.use { it.merge(theirs, project, System.currentTimeMillis()) }
            if (whole != theirs.trim()) modules.library.use { it.saveMemory(project, whole) }
            modules.memory.use { it.sent(whole) }
        } else modules.memory.use { it.takeOver(theirs, System.currentTimeMillis()) }
        show()
    }

    private fun choices() = modules.settings.use { it.read() }

    private companion object {
        const val REFRESH_MS = 5 * 60_000L
    }
}
