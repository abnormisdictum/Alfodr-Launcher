package launcher.toolservers

import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.withTimeoutOrNull
import launcher.contracts.AppAnswer
import launcher.contracts.Problem
import launcher.contracts.ServerTool
import launcher.contracts.ServerWire
import launcher.contracts.ToolServer
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Uses the tools of servers outside this phone, in the words of MCP. It only ever asks: no server can ask the launcher for anything.
 * What the servers lend is kept in [folder], so that nobody has to be asked before the tools are needed. [version] is the launcher's.
 */
class ToolServers(private val folder: File, private val wire: ServerWire, private val version: String) {
    /** How each server is spoken to, by its id, since the launcher started. */
    private val ways = ConcurrentHashMap<String, Way>()
    private val lent = ConcurrentHashMap<String, List<ServerTool>>()
    private val number = AtomicInteger()

    /** What [server] lent when it was last asked. */
    fun known(server: ToolServer): List<ServerTool> = lent[server.id]?.takeIf { it.isEmpty() || it.first().server == server } ?: toolsIn(kept(server.id), server).also { lent[server.id] = it }

    /** Asks [server] what it lends now, and keeps that. */
    suspend fun ask(server: ToolServer): List<ServerTool> {
        ways.remove(server.id)
        val all = JSONArray()
        var from: String? = null
        for (page in 1..MOST_PAGES) {
            val result = resultOf(ask(server, "tools/list", JSONObject().apply { from?.let { put("cursor", it) } }), server)
            result.optJSONArray("tools").objects().forEach(all::put)
            from = if (result.isNull("nextCursor")) break else result.getString("nextCursor")
        }
        folder.mkdirs()
        file(server.id).writeText(all.toString())
        return toolsIn(all, server).also { lent[server.id] = it }
    }

    /** [tool] as its server has it now. It is asked once after each start: the tool may be another by now, or gone. */
    suspend fun current(tool: ServerTool): ServerTool {
        val now = if (ways.containsKey(tool.server.id)) known(tool.server) else ask(tool.server)
        return now.find { it.name == tool.name } ?: throw Problem("${tool.server.called} doesn't offer that any more.")
    }

    /** Has the server of [tool] do it with these [values]. It is never asked twice: nobody could tell whether the first one worked. */
    suspend fun use(tool: ServerTool, values: Map<String, String>): AppAnswer {
        val schema = JSONObject(tool.tool.schema)
        val arguments = argumentsOf(schema, values)
        val answer = ask(tool.server, "tools/call", JSONObject().put("name", tool.name).put("arguments", arguments), mirrored(schema, arguments))
        if (saidNo(answer).isNotEmpty()) return AppAnswer("Not done: ${saidNo(answer)}")
        val result = resultOf(answer, tool.server)
        if (result.optString("resultType") == "input_required") throw Problem("${tool.server.called} asks for something that the launcher can't give, so nothing was done.")
        return answerOf(result)
    }

    /** Forgets what the server with this [id] lent. */
    fun forget(id: String) {
        lent.remove(id)
        ways.remove(id)
        file(id).delete()
    }

    private fun kept(id: String): JSONArray = try { file(id).takeIf(File::exists)?.let { JSONArray(it.readText()) } ?: JSONArray() } catch (_: JSONException) { JSONArray() }

    private fun file(id: String) = File(folder, "$id.json")

    /** Asks in the way that [server] understands. When it has ended the session, it did nothing yet, and a new one is begun. */
    private suspend fun ask(server: ToolServer, method: String, params: JSONObject, more: Map<String, String> = emptyMap()): Answer {
        val way = ways[server.id] ?: wayTo(server)
        val answer = send(server, way, method, params, more)
        return if (answer.code == GONE && way.session.isNotEmpty()) send(server, wayTo(server), method, params, more) else answer
    }

    /** Finds out which version of MCP [server] speaks. Only the newest knows the first question. */
    private suspend fun wayTo(server: ToolServer): Way {
        val newest = Way(NEWEST)
        val answer = send(server, newest, "server/discover", JSONObject())
        if (answer.code in REFUSALS) throw problemFor(answer, server)
        val way = if (answer.result?.optJSONArray("supportedVersions")?.toString()?.contains("\"$NEWEST\"") == true) newest else greet(server)
        return way.also { ways[server.id] = it }
    }

    /** Begins a session, as the older versions want it. */
    private suspend fun greet(server: ToolServer): Way {
        val answer = send(server, Way(OLDER.first()), "initialize", greeting(version))
        val spoken = resultOf(answer, server).optString("protocolVersion")
        if (spoken !in OLDER) throw Problem("${server.called} speaks a version of MCP that the launcher doesn't know.")
        return Way(spoken, answer.session).also { send(server, it, "notifications/initialized", JSONObject(), id = null) }
    }

    private suspend fun send(server: ToolServer, way: Way, method: String, params: JSONObject, more: Map<String, String> = emptyMap(), id: Int? = number.incrementAndGet()): Answer {
        val message = message(method, params, id, way, version).toString().toByteArray()
        val headers = headers(method, params, way) + if (way.version == NEWEST) more else emptyMap()
        return withTimeoutOrNull(PATIENCE_MS) { wire.post(server, message, headers) { answerIn(it, id) } } ?: throw Problem("${server.called} takes too long, so nobody can tell whether that was done.")
    }

    /** The server's own words for why it did nothing; "" when there are none. */
    private fun saidNo(answer: Answer) = if (answer.code in REFUSALS) "" else answer.error?.words("message").orEmpty().take(MOST_SAID)

    /** What the server says in [answer], or in words why it doesn't. */
    private fun resultOf(answer: Answer, server: ToolServer): JSONObject {
        if (saidNo(answer).isNotEmpty()) throw Problem("${server.called} says: ${saidNo(answer)}")
        return answer.result?.takeIf { answer.code in 200..299 } ?: throw problemFor(answer, server)
    }

    private companion object {
        const val MOST_PAGES = 20
        const val PATIENCE_MS = 120_000L
        const val MOST_SAID = 300
        const val GONE = 404

        /** After these, no other version would do better. */
        val REFUSALS = setOf(401, 403) + (300..399)
    }
}
