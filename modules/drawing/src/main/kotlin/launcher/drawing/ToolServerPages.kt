package launcher.drawing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import launcher.contracts.Agent
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.ServerAsks
import launcher.contracts.ServerTool
import launcher.contracts.ToolServer
import launcher.contracts.View

/** The servers outside this phone that lend tools. */
@Composable
internal fun ToolServersPage(view: View, on: (Event) -> Unit) = PageOf("Tool servers", { on(Event.Go(Page.SETTINGS)) }) {
    Warning("What your agents send to these servers leaves your phone and your LocalAI server. That can include things they read in your messages. Add only servers you trust.")
    Words("Servers that speak MCP, such as Home Assistant, give your agents more tools. The launcher connects to them. They can't connect to your phone.")
    Told(view)
    view.choices.toolServers.forEach { server ->
        SettingRow(server.called, "${server.host} · ${count(view.toolsOf(server))}", { on(Event.OpenToolServer(server)) }) {
            Switch(server.on, { on(Event.KeepToolServer(server.copy(on = it))) }, Modifier.semantics { contentDescription = "Use ${server.called}" })
        }
    }
    WideButton("Add a server", Modifier.fillMaxWidth(), strong = true) { on(Event.OpenToolServer()) }
    Words("None is used until you add it and switch it on.")
}

/** Where a server is added, or its address and key are changed. */
@Composable
internal fun EditServerPage(view: View, on: (Event) -> Unit) {
    val server = view.toolServer ?: return
    val isNew = view.choices.toolServers.none { it.id == server.id }
    var name by rememberSaveable(server.id) { mutableStateOf(server.name) }
    var address by rememberSaveable(server.id) { mutableStateOf(server.address) }
    val key = remember(server.id) { TextFieldState(server.key) }
    var plain by rememberSaveable(server.id) { mutableStateOf(server.plainAllowed) }
    var asks by rememberSaveable(server.id) { mutableStateOf(server.asks) }
    PageOf(if (isNew) "Add a server" else server.called, { on(if (isNew) Event.Go(Page.TOOL_SERVERS) else Event.Go(Page.TOOL_SERVER)) }) {
        Warning("This server gets whatever your agents send it.")
        OutlinedTextField(name, { name = it.take(MOST_IN_NAME) }, Modifier.fillMaxWidth(), label = { Text("Name") }, textStyle = Type.body, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
        OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth(), label = { Text("Address") }, textStyle = Type.body, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false))
        OutlinedSecureTextField(key, Modifier.fillMaxWidth(), label = { Text("Access key, if it needs one") })
        Words("The key is kept encrypted on this phone, and only goes to this address.")
        Words("For Home Assistant, add its “Model Context Protocol Server” integration there. The address ends with /api/mcp/assist, which has only the tools for your home. The key is a long-lived access token from your profile there, under Security.")
        if (address.trim().startsWith("http://")) PlainWarning(plain) { plain = it }
        DropDown("Ask for your yes", nameOf(asks).first, ServerAsks.entries.map { nameOf(it).first }) { asks = ServerAsks.entries[it] }
        Told(view)
        WideButton(if (view.reaching) "Connecting" else "Connect and list its tools", Modifier.fillMaxWidth(), strong = true) {
            if (!view.reaching) on(Event.ReachToolServer(server.copy(name = name.trim(), address = address.trim(), key = key.text.trim().toString(), plainAllowed = plain, asks = asks)))
        }
        if (isNew) Words("It stays off until you switch it on.")
    }
}

/** One server: whether it is used, when it asks, and who may use what of it. */
@Composable
internal fun ToolServerPage(view: View, on: (Event) -> Unit) {
    val server = view.toolServer ?: return
    val tools = view.toolsOf(server)
    PageOf(server.called, { on(Event.Go(Page.TOOL_SERVERS)) }) {
        Warning("It gets what your agents send it.")
        Told(view)
        SwitchRow("Use this server", if (server.on) "${count(tools)} for your agents" else "Off: no agent can use it", server.on) { on(Event.KeepToolServer(server.copy(on = it))) }
        Title("Ask for my yes")
        ServerAsks.entries.forEach { asks -> nameOf(asks).let { (name, about) -> ChoiceRow(name, about, asks == server.asks) { on(Event.KeepToolServer(server.copy(asks = asks))) } } }
        Words("The server itself says which of its tools only read. A tool that doesn't say so counts as a change.")
        Title("Who may use it")
        view.choices.agents.forEach { agent -> SettingRow(agent.called, allowed(agent, tools), { on(Event.OpenAgent(agent)); on(Event.Go(Page.AGENT_SERVER)) }) { Next() } }
        Title("The server")
        SettingRow("Its tools", count(tools), { on(Event.Go(Page.SERVER_TOOLS)) }) { Next() }
        SettingRow("Name, address and key", server.address, { on(Event.Go(Page.EDIT_SERVER)) }) { Next() }
        WideButton(if (view.reaching) "Asking" else "Ask for its tools again", Modifier.fillMaxWidth()) { if (!view.reaching) on(Event.ReachToolServer(server)) }
        SureButton("Remove this server", server.id, "Tap again to remove it and its key") { on(Event.DropToolServer(server)) }
    }
}

/** All that a server has. */
@Composable
internal fun ServerToolsPage(view: View, on: (Event) -> Unit) {
    val server = view.toolServer ?: return
    PageOf("Tools of ${server.called}", { on(Event.Go(Page.TOOL_SERVER)) }) {
        view.toolsOf(server).forEach { SettingRow(it.title, about(it), null) }
    }
}

/** What one agent may use of one server: nothing until the person ticks it. */
@Composable
internal fun AgentServerPage(view: View, on: (Event) -> Unit) {
    val server = view.toolServer ?: return
    val agent = view.agent ?: return
    val tools = view.toolsOf(server)
    fun allow(some: List<ServerTool>, it: Boolean) = some.map(ServerTool::id).toSet().let { ids -> on(Event.KeepAgent(agent.copy(outside = if (it) agent.outside + ids else agent.outside - ids))) }
    PageOf("${server.called} for ${agent.called}", { on(Event.Go(Page.AGENT_TOOLS)) }) {
        Words("The AI is told of every tool you tick, each time you ask it something. With fewer tools it answers faster and chooses better.")
        if (!server.on) Words("${server.called} is switched off, so none of them can be used now.")
        Tick("All tools", allowed(agent, tools), tools.isNotEmpty() && tools.all { it.id in agent.outside }) { allow(tools, it) }
        tools.forEach { tool -> Tick(tool.title, about(tool), tool.id in agent.outside) { allow(listOf(tool), it) } }
    }
}

/** The servers that are on, among the tools of [agent]. */
@Composable
internal fun ServerRows(agent: Agent, view: View, on: (Event) -> Unit) {
    val servers = view.choices.toolServers.filter(ToolServer::on)
    if (servers.isEmpty()) return
    Title("Tool servers")
    servers.forEach { server -> SettingRow(server.called, allowed(agent, view.toolsOf(server)), { on(Event.OpenToolServer(server)); on(Event.Go(Page.AGENT_SERVER)) }) { Next() } }
}

@Composable
private fun Tick(title: String, about: String, on: Boolean, onChange: (Boolean) -> Unit) = SettingRow(title, about, { onChange(!on) }) { Checkbox(on, onChange, Modifier.semantics { contentDescription = "Allow $title" }) }

@Composable
private fun Next() = Icon(Icons.next, null, tint = LocalPalette.current.soft)

/** The banner on top of every page that lets something out of the phone. */
@Composable
private fun Warning(text: String) {
    val colours = LocalPalette.current
    val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(colours.accent.copy(alpha = 0.1f)).border(2.dp, colours.accent, shape).padding(14.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp)) {
        Icon(Icons.warning, "Warning", tint = colours.accent)
        Text("Outside your phone. $text", Modifier.weight(1f), style = Type.body, color = colours.ink)
    }
}

/** The servers in a few words, for the list of settings. */
internal fun inShort(servers: List<ToolServer>): String = when {
    servers.isEmpty() -> "None. Such as Home Assistant"
    servers.none(ToolServer::on) -> "All off"
    else -> servers.filter(ToolServer::on).joinToString { it.called }
}

private fun View.toolsOf(server: ToolServer) = serverTools.filter { it.server.id == server.id }

private fun count(tools: List<ServerTool>) = if (tools.size == 1) "1 tool" else "${tools.size} tools"

private fun allowed(agent: Agent, tools: List<ServerTool>) = tools.count { it.id in agent.outside }.let { if (it == 0) "No tools allowed yet" else "$it of ${count(tools)} allowed" }

private fun about(tool: ServerTool) = (if (tool.looks) "Only reads" else "Can change things") + " · ${tool.name}"

private fun nameOf(asks: ServerAsks) = when (asks) {
    ServerAsks.ALWAYS -> "Every time" to "Also before reading"
    ServerAsks.CHANGES -> "Only before changes" to "Reading runs at once. After an agent read something private, it also asks before sending words there"
    ServerAsks.NEVER -> "Never" to "For a server you trust fully"
}

private const val MOST_IN_NAME = 40
