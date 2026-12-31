package launcher.contracts

import java.io.InputStream

/** When a tool server's tools wait for the person's yes. */
enum class ServerAsks { ALWAYS, CHANGES, NEVER }

/**
 * A server outside this phone that lends tools (MCP), such as Home Assistant. The person added it, and it is only used while it is [on].
 * [key] goes to this [address] alone. [plainAllowed] is the person's yes to an address without encryption.
 */
data class ToolServer(val id: String, val name: String = "", val address: String = "", val key: String = "", val plainAllowed: Boolean = false, val on: Boolean = false, val asks: ServerAsks = ServerAsks.CHANGES) {
    val called get() = name.ifBlank { "Unnamed server" }

    /** "home.example" from "https://home.example:8123/api/mcp". */
    val host get() = address.substringAfter("://").substringBefore('/').substringBefore(':')

    /** What the names of its tools begin with for an AI, so that none can pass for a tool of the launcher or of another server. */
    val mark get() = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(MOST_IN_MARK).ifEmpty { "server" }

    /** Without the key: this may end up in an error's text. */
    override fun toString() = "ToolServer($called, $address, $on)"

    private companion object { const val MOST_IN_MARK = 20 }
}

/** One tool of a [server], which calls it [name]. An AI knows it as [tool]. It either only [looks] or changes something, as far as the server says. */
data class ServerTool(val server: ToolServer, val name: String, val title: String, val tool: Tool, val looks: Boolean) {
    /** What [Agent.outside] has for this tool. */
    val id get() = "${server.id}/$name"
}

/** What a tool server answered: the [code] and [type] of HTTP, the [session] that it began, if any, and the [body]. */
class ServerReply(val code: Int, val type: String, val session: String, val body: InputStream)

/** The only way for a module to reach a tool server; the orchestrator hands it the connection manager's. */
interface ServerWire {
    /** Sends [message] to [server] with these [headers] besides its key, and gives what [read] makes of the answer. It never sends twice. */
    suspend fun <T> post(server: ToolServer, message: ByteArray, headers: Map<String, String>, read: (ServerReply) -> T): T
}
