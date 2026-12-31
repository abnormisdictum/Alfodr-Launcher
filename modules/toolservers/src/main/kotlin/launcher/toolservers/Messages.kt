package launcher.toolservers

import java.io.BufferedReader
import java.io.FilterInputStream
import java.io.InputStream
import launcher.contracts.Problem
import launcher.contracts.ServerReply
import launcher.contracts.ToolServer
import org.json.JSONException
import org.json.JSONObject

/* The messages of MCP over HTTP: https://modelcontextprotocol.io/specification/2026-07-28/basic/transports/streamable-http */

/** The version that needs no greeting: each message says all by itself. */
internal const val NEWEST = "2026-07-28"

/** The versions that begin with a greeting, the latest first. The launcher uses only what all of them have. */
internal val OLDER = listOf("2025-11-25", "2025-06-18", "2025-03-26")

private const val MOST_BYTES = 8_000_000
private const val META = "io.modelcontextprotocol/"

/** How a server is spoken to: in this [version] of MCP and, in an older one, in the [session] that its greeting began. */
internal data class Way(val version: String, val session: String = "")

/** What the launcher is called there. It says nothing about the phone or the person. */
private fun launcher(version: String) = JSONObject().put("name", "Alfodr Launcher").put("version", version)

/** A request, or a mere notice when it has no [id]. In the newest version, each says what the [launcher] is and speaks. */
internal fun message(method: String, params: JSONObject, id: Int?, way: Way, launcher: String): JSONObject {
    if (way.version == NEWEST) params.put("_meta", JSONObject().put(META + "protocolVersion", NEWEST).put(META + "clientInfo", launcher(launcher)).put(META + "clientCapabilities", JSONObject()))
    return JSONObject().put("jsonrpc", "2.0").put("method", method).put("params", params).apply { if (id != null) put("id", id) }
}

internal fun greeting(launcher: String) = JSONObject().put("protocolVersion", OLDER.first()).put("capabilities", JSONObject()).put("clientInfo", launcher(launcher))

/** What HTTP says about a message: the newest version wants to see there what it is about, and older ones the session. */
internal fun headers(method: String, params: JSONObject, way: Way): Map<String, String> = buildMap {
    put("Accept", "application/json, text/event-stream")
    if (method != "initialize") put("MCP-Protocol-Version", way.version)
    if (way.session.isNotEmpty()) put("Mcp-Session-Id", way.session)
    if (way.version == NEWEST) { put("Mcp-Method", method); if (method == "tools/call") put("Mcp-Name", headerValue(params.getString("name"))) }
}

/** An answer: its HTTP [code], the [session] that it began, and what it [says], if that is a message of MCP. */
internal class Answer(val code: Int, val session: String, val says: JSONObject?) {
    val result: JSONObject? get() = says?.optJSONObject("result")
    val error: JSONObject? get() = says?.optJSONObject("error")
}

/** Reads the answer to the request with this [id], which comes alone or as one of several events. */
internal fun answerIn(reply: ServerReply, id: Int?): Answer {
    val body = Limited(reply.body).bufferedReader()
    val says = if (reply.type.startsWith("text/event-stream")) body.answerTo(id) else messageIn(body.readText())
    return Answer(reply.code, reply.session, says)
}

/** Ends what never does by itself. */
private class Limited(from: InputStream) : FilterInputStream(from) {
    private var left = MOST_BYTES

    override fun read(): Int = super.read().also { count(1) }

    override fun read(into: ByteArray, at: Int, most: Int): Int = super.read(into, at, most).also(::count)

    private fun count(more: Int) {
        left -= more
        if (left < 0) throw Problem("That server's answer is too long.")
    }
}

private fun messageIn(text: String): JSONObject? = try { JSONObject(text) } catch (_: JSONException) { null }

/** The one event that answers the request with this [id]. The server may tell of other things first, and may leave the line open after it. */
private fun BufferedReader.answerTo(id: Int?): JSONObject? {
    val event = StringBuilder()
    while (true) {
        val line = readLine()
        if (!line.isNullOrEmpty()) { if (line.startsWith("data:")) event.append(line.removePrefix("data:").removePrefix(" ")).append('\n'); continue }
        messageIn(event.toString())?.takeIf { (it.has("result") || it.has("error")) && it.optInt("id", -1) == id }?.let { return it }
        event.clear()
        if (line == null) return null
    }
}

/** What the person is told when [server] doesn't do what was asked. */
internal fun problemFor(answer: Answer, server: ToolServer): Problem = Problem(when (answer.code) {
    401, 403 -> "${server.called} didn't accept the access key."
    in 300..399 -> "${server.called} sent the launcher to another address, which it never follows. Enter the final address."
    404, 405 -> "There is no tool server at that address."
    in 500..599 -> "${server.called} ran into a problem."
    else -> "${server.called} gave an answer that the launcher can't read. Is that the address of its MCP server?"
})
