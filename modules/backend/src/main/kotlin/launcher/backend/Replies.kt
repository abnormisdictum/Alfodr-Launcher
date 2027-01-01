package launcher.backend

import java.io.InputStream
import launcher.contracts.Message
import launcher.contracts.Problem
import launcher.contracts.Role
import launcher.contracts.Thought
import launcher.contracts.Tool
import launcher.contracts.ToolCall
import launcher.contracts.json
import launcher.contracts.readValues
import org.json.JSONArray
import org.json.JSONObject

/** What /v1/chat/completions is asked. */
internal fun chatRequest(model: String, messages: List<Message>, tools: List<Tool>, mayThink: Boolean = true): JSONObject {
    val request = JSONObject().put("model", model).put("stream", true).put("max_tokens", MOST_TOKENS).put("messages", JSONArray(messages.map { json(it) }))
    if (tools.isNotEmpty()) request.put("tools", JSONArray(tools.map { json(it) }))
    if (!mayThink) request.put("reasoning_effort", "none")
    return request
}

/** Far more than any answer here needs: it only ends one that would go on for ever. */
private const val MOST_TOKENS = 4_096

/** Reads a streamed reply to its end; [onWords] hears the text so far each time there is more, and [onThoughts] the thoughts. Null when there are more than [mostThoughts] letters of those before anything else came. */
internal fun readReply(answer: InputStream, mostThoughts: Int, onThoughts: (List<Thought>) -> Unit, onWords: (String) -> Unit): Message? {
    val words = StringBuilder()
    val reasons = StringBuilder()
    val calls = sortedMapOf<Int, PartialCall>()
    var finished = false
    for (event in events(answer)) {
        if (event.has("error")) throw Problem("Your server ran into a problem while answering.")
        val choice = event.optJSONArray("choices").objects().firstOrNull() ?: continue
        finished = finished || choice.text("finish_reason").isNotEmpty()
        val piece = choice.optJSONObject("delta") ?: continue
        piece.optJSONArray("tool_calls").objects().forEach { calls.getOrPut(it.optInt("index")) { PartialCall() }.add(it) }
        val content = piece.text("content")
        val reason = piece.text("reasoning").ifEmpty { piece.text("reasoning_content") }
        if (reason.isNotEmpty()) reasons.append(reason)
        if (content.isNotEmpty()) onWords(withoutThoughts(words.append(content).toString()))
        val thoughts = (reasons.toString() + thoughtsIn(words.toString())).trim()
        if (thoughts.isNotEmpty() && (reason.isNotEmpty() || content.isNotEmpty())) onThoughts(listOf(Thought(thoughts)))
        if (thoughts.length > mostThoughts && calls.isEmpty() && withoutThoughts(words.toString()).isEmpty()) return null
    }
    if (!finished) throw Problem("The connection to your server dropped.", unreachable = true)
    return Message(Role.ASSISTANT, withoutThoughts(words.toString()), calls.map { (index, call) -> call.whole(index) })
}

/** The JSON of each "data:" line, up to the one that says the stream is done. */
internal fun events(answer: InputStream): Sequence<JSONObject> = answer.bufferedReader().lineSequence()
    .filter { it.startsWith("data:") }.map { it.removePrefix("data:").trim() }
    .takeWhile { it != "[DONE]" }.filter(String::isNotEmpty).map(::JSONObject)

/** Some models write what they think between these marks; that is not part of the answer. */
private val THOUGHTS = Regex("(?s)<think>(.*?)(</think>|\\z)")

internal fun withoutThoughts(text: String) = text.replace(THOUGHTS, "").trimStart()

internal fun thoughtsIn(text: String) = THOUGHTS.findAll(text).joinToString("\n") { it.groupValues[1].trim() }

/** A tool call that arrives bit by bit: its id and name once, its arguments in pieces. */
private class PartialCall {
    private var id = ""
    private var name = ""
    private val arguments = StringBuilder()

    fun add(piece: JSONObject) {
        val function = piece.optJSONObject("function") ?: JSONObject()
        id = id.ifEmpty { piece.text("id") }
        name = name.ifEmpty { function.text("name") }
        arguments.append(function.text("arguments"))
    }

    fun whole(index: Int) = ToolCall(id.ifEmpty { "call_$index" }, name, readValues(arguments.toString()))
}
