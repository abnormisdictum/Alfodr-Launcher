package launcher.memory

import java.io.File
import java.security.GeneralSecurityException
import java.util.UUID
import launcher.contracts.Note
import launcher.contracts.Problem
import launcher.contracts.Source
import org.json.JSONException

/**
 * Keeps what the agents know about the person, in [file], encrypted by [lock] and read again by [open].
 * Until version 0.2.20 the server had the original and [old] was the phone's copy: that is taken over once.
 */
class Memory(private val file: File, private val old: File, private val lock: (String) -> String, private val open: (String) -> String) {

    @Synchronized fun notes(): List<Note> = read().notes

    /** Whether the server may still have something from before that the phone's copy lacked. */
    @Synchronized fun waitsForServer(): Boolean = read().waits

    /** Keeps [text] as something new, unless it is known already. */
    @Synchronized fun learn(text: String, source: Source, now: Long): Note =
        read().notes.find { it.text == plain(text) } ?: keep(Note(UUID.randomUUID().toString(), text, now, source))

    /** Keeps [note] in place of the one with its id, or as a new one. */
    @Synchronized fun keep(note: Note): Note {
        val kept = read()
        val text = plain(note.text).ifEmpty { throw Problem("There is nothing to remember yet.") }
        val before = kept.notes.find { it.id == note.id }
        val new = note.copy(text = text, before = if (before == null || before.text == text) note.before else before.text)
        val notes = kept.notes.filter { it.id != note.id && it.text != text } + new
        if (size(notes) > MOST_BYTES && size(notes) > size(kept.notes)) throw Problem("Memory is full. Forget something first, in Settings, Memory.")
        write(kept.copy(notes = notes))
        return new
    }

    @Synchronized fun forget(note: Note) = read().let { kept -> write(kept.copy(notes = kept.notes.filter { it.id != note.id })) }

    /** Forgets everything, also when it can't be read any more. */
    @Synchronized fun clear() {
        val onServer = try { read() } catch (unreadable: Problem) { Kept() }
        write(onServer.copy(notes = emptyList(), waits = false))
    }

    /** Adds what [theirs], the server's memory, has from before and the phone's copy lacked. After that, the server's is of no more interest. */
    @Synchronized fun takeOver(theirs: String, now: Long) {
        val kept = read()
        write(Kept(kept.notes + fresh(kept, linesIn(theirs) - kept.onServer, now)))
    }

    /** Forgets what the server had, so that the next [merge] puts both sides together and loses nothing. */
    @Synchronized fun startOver() = write(read().copy(onServer = emptySet(), project = ""))

    /**
     * Brings the phone up to date with [theirs], the memory of the server's [project], and gives what the server should have.
     * What was there last time and is missing on one side now was forgotten there. An empty memory on the server makes the phone forget nothing: it may be a new one.
     */
    @Synchronized fun merge(theirs: String, project: String, now: Long): String {
        val kept = read()
        val there = linesIn(theirs)
        val known = if (project == kept.project && there.isNotEmpty()) kept.onServer else emptySet()
        val left = kept.notes.filter { it.onlyFor.isNotEmpty() || it.text !in known - there }
        val notes = left + fresh(kept, there - known, now)
        write(Kept(notes, there, project))
        val shared = notes.filter { it.onlyFor.isEmpty() }.map(Note::text)
        val whole = (theirs.lines().filter { line -> plain(line).let { it.isEmpty() || it in shared } } + (shared - there).map { "- $it" }).joinToString("\n").trim()
        if (whole.toByteArray().size > MOST_BYTES) throw Problem("Your server can't hold that much memory. Forget something first.")
        return whole
    }

    /** The server has [whole] now. */
    @Synchronized fun sent(whole: String) = write(read().copy(onServer = linesIn(whole)))

    /** Notes for those [lines] of the server that [kept] doesn't have. */
    private fun fresh(kept: Kept, lines: Set<String>, now: Long) = (lines - kept.notes.map(Note::text).toSet()).map { Note(UUID.randomUUID().toString(), it, now, Source.SERVER) }

    private fun read(): Kept = if (file.exists()) opened() else if (old.exists()) firstTime() else Kept()

    private fun opened(): Kept = try {
        Kept.from(open(file.readText()))
    } catch (locked: GeneralSecurityException) {
        throw unreadable(locked)
    } catch (damaged: IllegalArgumentException) {
        throw unreadable(damaged)
    } catch (damaged: JSONException) {
        throw unreadable(damaged)
    }

    private fun unreadable(why: Exception) = Problem("The phone can't read its memory. If that stays so, “Forget everything” in Settings, Memory, starts a new one.", cause = why)

    private fun firstTime(): Kept {
        val lines = linesIn(old.readText())
        val kept = Kept(fresh(Kept(), lines, old.lastModified()), lines, waits = true)
        write(kept)
        old.delete()
        return kept
    }

    /** Never leaves half a file behind. */
    private fun write(kept: Kept) {
        val next = File(file.path + ".new")
        file.parentFile?.mkdirs()
        next.writeText(lock(kept.toJson()))
        if (!next.renameTo(file)) throw Problem("The phone couldn't save its memory.")
    }

    private fun size(notes: List<Note>) = notes.sumOf { it.text.toByteArray().size + 3 }

    private fun linesIn(text: String): Set<String> = text.lines().map(::plain).filter(String::isNotEmpty).toSet()

    /** [line] as one line, without the sign of a list before it. */
    private fun plain(line: String) = line.replace(Regex("\\s+"), " ").trim().replace(Regex("^([-*+] )+"), "")

    private companion object {
        /** LocalAI's limit for one memory file. It also keeps what every request carries short. */
        const val MOST_BYTES = 16 * 1024
    }
}
