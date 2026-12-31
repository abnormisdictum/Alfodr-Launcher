package launcher.app

import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import launcher.contracts.Problem
import launcher.contracts.ToolServer
import launcher.contracts.View

/** Adds, changes and removes the servers with tools. None is there until the person adds it, and none is used until they switch it on. */
class ServerKeeper(private val modules: Modules, private val upkeep: Upkeep, private val view: MutableStateFlow<View>) {

    /** Shows [server], or an empty one, which is only kept once it has told its tools. */
    fun open(server: ToolServer?) = view.update { it.copy(toolServer = server ?: ToolServer(UUID.randomUUID().toString(), address = "https://")) }

    /** Shows the tools of all servers, as far as they are known. */
    fun show() {
        val tools = view.value.choices.toolServers.flatMap { server -> modules.toolServers.use { it.known(server) } }
        view.update { it.copy(serverTools = tools) }
    }

    /** Asks [server] for its tools, and keeps it when that worked. */
    suspend fun reach(server: ToolServer) {
        check(server)
        view.update { it.copy(reaching = true) }
        try {
            modules.toolServers.use { it.ask(server) }
        } finally {
            view.update { it.copy(reaching = false) }
        }
        keep(server)
    }

    fun keep(server: ToolServer) {
        upkeep.choose { now -> now.copy(toolServers = if (now.toolServers.any { it.id == server.id }) now.toolServers.map { if (it.id == server.id) server else it } else now.toolServers + server) }
        open(server)
        show()
    }

    /** Removes [server] with its key, its tools, and what the agents were allowed to use of it. */
    fun drop(server: ToolServer) {
        upkeep.choose { now -> now.copy(toolServers = now.toolServers.filter { it.id != server.id }, agents = now.agents.map { agent -> agent.copy(outside = agent.outside.filterNot { it.startsWith("${server.id}/") }.toSet()) }) }
        modules.toolServers.use { it.forget(server.id) }
        show()
    }

    /** An AI tells servers apart by their names. */
    private fun check(server: ToolServer) {
        if (server.name.isBlank()) throw Problem("Give the server a name first.")
        if (view.value.choices.toolServers.any { it.id != server.id && it.mark == server.mark }) throw Problem("You already have a server with a name like that. Please choose another one.")
    }
}
