package launcher.drawing

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import launcher.contracts.Agent
import launcher.contracts.Choices
import launcher.contracts.Domain
import launcher.contracts.Event
import launcher.contracts.MEMORY
import launcher.contracts.Page
import launcher.contracts.Use
import launcher.contracts.View
import launcher.contracts.agent
import launcher.contracts.standIn

/** Everyone the person can talk to. The circle chooses who answers, the rest of a row opens its page. */
@Composable
internal fun AgentsPage(view: View, on: (Event) -> Unit) = PageOf("Agents", { on(Event.Go(Page.SETTINGS)) }) {
    val choices = view.choices
    Words("Each one has its own instructions, model and tools. The chosen one answers you.")
    choices.agents.forEach { agent ->
        SettingRow(agent.called, about(agent, view), { on(Event.OpenAgent(agent)) }) {
            RadioButton(agent.id == choices.agent.id, { on(Event.ChooseAgent(agent)) }, Modifier.semantics { contentDescription = "Let ${agent.called} answer" })
        }
    }
    WideButton("New agent", Modifier.fillMaxWidth(), strong = true) { on(Event.OpenAgent()) }
    StandIn(choices, on)
}

/** Who answers while the server is away. Only an agent on this phone can. */
@Composable
private fun StandIn(choices: Choices, on: (Event) -> Unit) {
    val able = choices.agents.filter(Agent::onPhone)
    if (able.isEmpty()) return SettingRow(AWAY, "Nobody answers. An agent whose model is on this phone could", {})
    DropDown(AWAY, choices.standIn?.let { "Use “${it.called}”" } ?: NOBODY, listOf(NOBODY) + able.map { "Use “${it.called}”" }) { on(Event.Choose(choices.copy(standInId = if (it == 0) "" else able[it - 1].id))) }
}

/** Where one agent is made and changed. Every change is kept at once. */
@Composable
internal fun AgentPage(view: View, on: (Event) -> Unit) {
    val agent = view.agent ?: return
    var name by rememberSaveable(agent.id) { mutableStateOf(agent.name) }
    var behaviour by rememberSaveable(agent.id) { mutableStateOf(agent.behaviour) }
    fun keep(changed: Agent) = on(Event.KeepAgent(changed.copy(name = name, behaviour = behaviour)))
    PageOf(name.ifBlank { "New agent" }, { on(Event.Go(Page.AGENTS)) }) {
        OutlinedTextField(name, { name = it.take(MOST_IN_NAME); keep(agent) }, Modifier.fillMaxWidth(), label = { Text("Name") }, textStyle = Type.body, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
        OutlinedTextField(
            behaviour, { behaviour = it.take(MOST_LETTERS); keep(agent) }, Modifier.fillMaxWidth(), label = { Text("How it should behave") }, placeholder = { Text("Such as: Be warm and brief. Call me Sam.") }, textStyle = Type.body, minLines = 3,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        ModelChoice(agent, view, ::keep)
        if (agent.onPhone) { PhoneModel(view, Use.CHAT, on); Downloads(view.offline.downloads, on) }
        SwitchRow("Show its thinking", "A bulb beside its answers tells how it got there", agent.showThinking) { keep(agent.copy(showThinking = it)) }
        SettingRow("Tools", toolsOf(agent, view), { on(Event.Go(Page.AGENT_TOOLS)) })
        SettingRow("Knowledge", knowledgeOf(agent, view), { on(Event.Go(Page.AGENT_KNOWLEDGE)) })
        SwitchRow("Uses memory", if (view.choices.keepsMemory) "Reads it, and may add to it" else "Memory is off for all agents", view.choices.keepsMemory && MEMORY !in agent.off) { keep(agent.copy(off = if (it) agent.off - MEMORY else agent.off + MEMORY)) }
        if (view.choices.agents.any { it.id == agent.id } && view.choices.agents.size > 1) DropButton(agent, on)
        Words("Changes are kept at once. Whatever you write here, calls and messages still wait for your yes.")
    }
}

/** One of the server's models, or the one on this phone. */
@Composable
private fun ModelChoice(agent: Agent, view: View, keep: (Agent) -> Unit) {
    val models = view.check.models.filter { Use.CHAT in it.uses }.map { it.id }
    DropDown("Model", if (agent.onPhone) HERE else "${agent.model.ifEmpty { "Your server's first" }} · your server", models.map { "$it · your server" } + HERE) { keep(if (it < models.size) agent.copy(model = models[it], onPhone = false) else agent.copy(onPhone = true)) }
    if (view.check.problem.isNotEmpty()) Text(view.check.problem, style = Type.small, color = LocalPalette.current.accent)
}

/** Asks once more, as nothing brings the agent back. */
@Composable
private fun DropButton(agent: Agent, on: (Event) -> Unit) {
    var sure by rememberSaveable(agent.id) { mutableStateOf(false) }
    WideButton(if (sure) "Tap again to delete “${agent.called}” for good" else "Delete this agent", Modifier.fillMaxWidth()) { if (sure) on(Event.DropAgent(agent)) else sure = true }
}

/** What one agent may use: a row for each app that lends tools, and for each part of the phone that the launcher itself has tools for. */
@Composable
internal fun AgentToolsPage(view: View, on: (Event) -> Unit) {
    val agent = view.agent ?: return
    PageOf("${agent.called}'s tools", { on(Event.Go(Page.AGENT)) }) {
        Words("The AI is never told of a tool that is off here, and is refused if it asks for one.")
        if (view.lenders.isNotEmpty()) {
            Title("Your apps")
            view.lenders.forEach { app -> ToolRow(agent, app.id, app.label, "All that it allows", on) }
            Words("What each app allows is set inside that app.")
        }
        ServerRows(agent, view, on)
        Title("The launcher's own")
        Domain.entries.forEach { domain -> nameOf(domain).let { (name, about) -> ToolRow(agent, domain.name, name, about, on) } }
    }
}

@Composable
internal fun ToolRow(agent: Agent, source: String, name: String, about: String, on: (Event) -> Unit) {
    val allowed = source !in agent.off
    fun allow(it: Boolean) = on(Event.KeepAgent(agent.copy(off = if (it) agent.off - source else agent.off + source)))
    SettingRow(name, about, { allow(!allowed) }) { Checkbox(allowed, ::allow, Modifier.semantics { contentDescription = "Allow $name" }) }
}

/** Who answers now, on the home screen. A tap lets another one answer. */
@Composable
internal fun AgentChip(choices: Choices, on: (Event) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val colours = LocalPalette.current
    val shape = RoundedCornerShape(24.dp)
    Box {
        Row(
            Modifier.heightIn(min = 48.dp).widthIn(max = 220.dp).clip(shape).border(1.5.dp, colours.soft, shape).clickable(role = Role.Button) { open = true }
                .semantics(mergeDescendants = true) { contentDescription = "${choices.agent.called} answers. Change" }.padding(horizontal = 16.dp),
            Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
        ) {
            Text(choices.agent.called, Modifier.weight(1f, fill = false), style = Type.button, color = colours.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.down, null, tint = colours.ink)
        }
        DropdownMenu(open, { open = false }) {
            choices.agents.forEach { agent -> DropdownMenuItem({ Text(agent.called, style = Type.body) }, { open = false; on(Event.ChooseAgent(agent)) }) }
        }
    }
}

private fun about(agent: Agent, view: View) = "${if (agent.onPhone) HERE else "${agent.model.ifEmpty { "No model yet" }} · your server"} · ${toolsOf(agent, view).replaceFirstChar(Char::lowercase)}"

/** What it may use, in a few words. Apps that are no longer on the phone don't count. */
private fun toolsOf(agent: Agent, view: View): String {
    val outside = view.serverTools.count { it.server.on && it.id in agent.outside }
    return phoneToolsOf(agent, view) + if (outside == 0) "" else ", and $outside from tool servers"
}

private fun phoneToolsOf(agent: Agent, view: View): String {
    val names = view.lenders.associate { it.id to it.label } + Domain.entries.associate { it.name to nameOf(it).first }
    val off = names.filterKeys { it in agent.off }.values
    return when {
        off.isEmpty() -> "All tools"
        off.size == names.size -> "No tools"
        off.size > MOST_NAMED -> "${names.size - off.size} of ${names.size} groups of tools"
        else -> "All tools but ${off.joinToString()}"
    }
}

private fun nameOf(domain: Domain) = when (domain) {
    Domain.CALLS -> "Calls" to "Call, answer, and who called"
    Domain.MESSAGES -> "Messages" to "SMS and chat messages"
    Domain.EMAIL -> "Email" to "Through your mail app"
    Domain.CONTACTS -> "Contacts" to "Look up, add and change"
    Domain.CALENDAR -> "Calendar" to "Read, add and change"
    Domain.CLOCK -> "Clock" to "Alarms, timers and reminders"
    Domain.NOTIFICATIONS -> "Notifications" to "Read, reply and clear"
    Domain.APPS -> "Apps" to "Open them, and what they offer"
    Domain.MEDIA -> "Music" to "Play, pause and what is playing"
    Domain.PLACES -> "Places" to "Maps, the way, and where you are"
    Domain.FILES -> "Files" to "Photos, camera and clipboard"
    Domain.DEVICE -> "Phone settings" to "Volume, torch, battery and the like"
}

private const val AWAY = "When your server can't be reached"
private const val NOBODY = "Nobody answers"
private const val HERE = "On this phone"
private const val MOST_IN_NAME = 40
private const val MOST_LETTERS = 4_000
private const val MOST_NAMED = 3
