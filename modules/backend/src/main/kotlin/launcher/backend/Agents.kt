package launcher.backend

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import launcher.contracts.Agent
import launcher.contracts.Attachment
import launcher.contracts.Problem
import launcher.contracts.Refused
import launcher.contracts.Thought
import launcher.contracts.WebRequest
import launcher.contracts.Wire
import org.json.JSONObject

/** The agents that the person made on the server. LocalAI runs them, with their tools, in chats of their own. */
class Agents(private val wire: Wire) {

    /** The agents that can be asked now. A server without agents has none. */
    suspend fun all(): List<Agent> = try {
        wire.json("GET", "$CHATS/agents").optJSONArray("agents").objects().filterNot { it.optBoolean("paused") }.map { Agent(it.getString("id"), it.text("name"), it.text("project_id")) }
    } catch (none: Problem) {
        if (none.unreachable) throw none else emptyList()
    }

    /** Begins a chat with [agent] and gives its id. [model] thinks when the agent has none of its own. An agent of another project keeps its chats there. */
    suspend fun begin(agent: Agent, model: String, project: String): String =
        wire.json("POST", CHATS, JSONObject().put("title", "Launcher").put("agent_id", agent.id).put("model", model).put("project_id", agent.project.ifEmpty { project })).getString("id")

    /** Whether the chat [id] is still there. */
    suspend fun has(id: String): Boolean = try { state(id); true } catch (gone: Problem) { if ((gone.cause as? Refused)?.code == 404) false else throw gone }

    /**
     * Gives [text] and [files] to the agent in the chat [id] and waits for its answer. [onWords] hears it as far as it is
     * written, and nothing when the agent begins anew after using a tool; [onThoughts] hears what it thought and
     * which tools it used so far. When nobody waits any more, the agent stops too.
     */
    suspend fun ask(id: String, text: String, files: List<Attachment> = emptyList(), onThoughts: (List<Thought>) -> Unit = {}, onWords: (String) -> Unit): String = coroutineScope {
        val before = lines(id, 0).lastOrNull()?.getLong("seq") ?: 0
        val ended = Channel<Unit>(Channel.CONFLATED)
        val listening = listen(id, onThoughts, onWords) { ended.trySend(Unit) }
        var answered = false
        try {
            if (files.isEmpty()) wire.json("POST", "${path(id)}/messages", JSONObject().put("text", text)) else sendWith(files, id, text)
            val answer = withTimeoutOrNull(MOST_MS) { answerAfter(id, before, ended) } ?: throw Problem("The agent took too long, so it was stopped.")
            answered = true
            answer
        } finally {
            listening.cancel()
            if (!answered) withContext(NonCancellable) { stop(id) }
        }
    }

    private suspend fun sendWith(files: List<Attachment>, id: String, text: String) {
        val form = files.fold(Form().field("text", text)) { all, file -> all.file("files", file.name.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_"), file.type, file.content) }
        wire.ask(WebRequest("POST", "${path(id)}/messages", form.bytes(), form.type)) { it.bufferedReader().readText() }
    }

    /** Follows the chat [id] from now on. It only shows the answer sooner, so nothing is said when it fails: the answer is asked for as well. */
    private suspend fun CoroutineScope.listen(id: String, onThoughts: (List<Thought>) -> Unit, onWords: (String) -> Unit, onEnd: () -> Unit): Job {
        val open = CompletableDeferred<Unit>()
        val listening = launch {
            try {
                wire.ask(WebRequest("GET", "${path(id)}/events")) { stream -> open.complete(Unit); readChat(events(stream), onThoughts, onWords, onEnd) }
            } catch (_: Problem) {
                open.complete(Unit)
            }
        }
        withTimeoutOrNull(OPEN_MS) { open.await() }
        return listening
    }

    /** Looks for the answer whenever a turn [ended], and now and then in case that wasn't heard. */
    private suspend fun answerAfter(id: String, before: Long, ended: Channel<Unit>): String {
        while (true) {
            val state = state(id)
            if (state.optJSONObject("host_consent") != null) throw Problem("The agent wants to run a command that needs your yes in LocalAI, so it was stopped.")
            val last = if (state.optBoolean("running")) null else lines(id, before).lastOrNull { it.text("role") in setOf("assistant", "failure") }
            if (last != null) return if (last.text("role") == "failure" && !askedWrongly(last.text("text"))) throw Problem("The agent couldn't finish: ${last.text("text")}") else withoutThoughts(last.text("text")).take(MOST_LETTERS)
            withTimeoutOrNull(LOOK_MS) { ended.receive() }
        }
    }

    private suspend fun stop(id: String) {
        try { wire.json("POST", "${path(id)}/stop", JSONObject()) } catch (_: Problem) { /* It ends by itself. */ }
    }

    private suspend fun state(id: String) = wire.json("GET", path(id))

    /** Every line of the chat [id] after the one numbered [after]; the server gives them page by page. */
    private suspend fun lines(id: String, after: Long): List<JSONObject> {
        val page = wire.json("GET", "${path(id)}/messages?after=$after&limit=$PAGE").optJSONArray("messages").objects()
        return if (page.size < PAGE) page else page + lines(id, page.last().getLong("seq"))
    }

    private fun path(id: String) = "$CHATS/${encoded(id)}"

    private companion object {
        const val CHATS = "/api/chats"
        const val PAGE = 1_000
        const val LOOK_MS = 700L
        const val OPEN_MS = 2_000L
        const val MOST_MS = 5 * 60_000L
        const val MOST_LETTERS = 8_000
    }
}

/** Reads what a chat tells while an agent works: its words and thoughts in pieces, the tools it uses, and the end of each turn. */
private fun readChat(events: Sequence<JSONObject>, onThoughts: (List<Thought>) -> Unit, onWords: (String) -> Unit, onEnd: () -> Unit) {
    val words = StringBuilder()
    var thoughts = emptyList<Thought>()
    for (event in events) when (event.text("kind")) {
        "text" -> onWords(withoutThoughts(words.append(event.text("text")).toString()))
        "reasoning" -> { thoughts = thoughts.and(event.text("text")); onThoughts(thoughts) }
        "turn_start" -> { words.clear(); onWords("") }
        "tool_start" -> {
            words.clear()
            onWords("")
            event.optJSONObject("tool")?.let { thoughts = thoughts + Thought(it.text("summary"), it.text("name")); onThoughts(thoughts) }
        }
        "turn_end" -> onEnd()
    }
}

/** These thoughts with [more] of the last one, or a new one after a tool. */
private fun List<Thought>.and(more: String): List<Thought> {
    val last = lastOrNull()?.takeIf { it.tool.isEmpty() } ?: return this + Thought(more.trimStart())
    return dropLast(1) + Thought(last.text + more)
}
