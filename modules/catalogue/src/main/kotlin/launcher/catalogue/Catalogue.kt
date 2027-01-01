package launcher.catalogue

import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.AppTool
import launcher.contracts.Domain
import launcher.contracts.KNOWLEDGE
import launcher.contracts.MEMORY
import launcher.contracts.PhoneTool
import launcher.contracts.Problem
import launcher.contracts.ServerTool
import launcher.contracts.Tool
import launcher.contracts.ToolCall
import launcher.contracts.isOwn

/**
 * Every tool that an AI may ask for, whoever provides it: the launcher's own [phone] tools, other apps on this phone that have [lent] some, and
 * the tool servers [outside]. A tool of another app takes the place of the launcher's own with the same name, also when it was switched off there.
 */
class Catalogue(private val phone: () -> List<PhoneTool>, private val lent: () -> List<AppTool> = { emptyList() }, private val outside: () -> List<ServerTool> = { emptyList() }) {

    /** What an AI model may ask for with the access that is [allowed]: less when it is a [small] one, and more in the domains it has [found], but nothing from a source that is [off]. */
    fun tools(small: Boolean, allowed: Set<Access>, found: Set<Domain> = emptySet(), off: Set<String> = emptySet()): List<Tool> {
        val searched = if (small) emptyList() else found.flatMap { tools(it, allowed) }
        val atOnce = possible(allowed).filter { if (small) it.few else it.basic }.mapNotNull(::best)
        val own = OWN_TOOLS.filter { !small || it.name in FEW }
        return (searched + atOnce + own).distinctBy(Tool::name).filter { sourceOf(it.name) !in off }
    }

    /** What an AI may ask for besides, while a conversation goes on by itself. */
    fun endingTool(): Tool = ENDING_TOOL

    /** What there is for one part of the phone, without the sources that are [off]. */
    fun tools(domain: Domain, allowed: Set<Access>, off: Set<String> = emptySet()): List<Tool> {
        val own = possible(allowed).filter { it.listed && it.lent.domain == domain }.mapNotNull(::best)
        val more = lent().filter { it.domain == domain && it.on }.map(AppTool::tool)
        return (own + more).distinctBy(Tool::name).filter { sourceOf(it.name) !in off }
    }

    /** Every tool on this phone, whether it is switched on or not, without the sources that are [off]. Each name is there once, from who does it. */
    fun onPhone(allowed: Set<Access>, off: Set<String>): List<AppTool> =
        (lent() + possible(allowed).map(PhoneTool::lent)).map { it.tool.name }.distinct().mapNotNull(::provided).filter { sourceOf(it.tool.name) !in off }

    /** The tools of tool servers that an agent has [allowed], each by its id. */
    fun outsideTools(allowed: Set<String>): List<Tool> = outside().filter { it.id in allowed }.map(ServerTool::tool)

    /** Where the tool called [name] comes from: the id of the app that lends it, or the name of the launcher's own domain. Null for what belongs to neither a part of the phone, nor the memory, nor Knowledge. */
    fun sourceOf(name: String): String? = provided(name)?.run { if (isOwn) domain.name else app.id } ?: OWN_SOURCES[name]

    /** The part of the phone that [call] is about, if any. */
    fun domainOf(call: ToolCall): Domain? = provided(call.tool)?.domain

    /** The action a model asks for. */
    fun action(call: ToolCall): Action.Own = provided(call.tool)?.let { useOf(it, call.values) } ?: outsideTool(call.tool)?.let { Action.UseServerTool(it, call.values) } ?: ownAction(call)

    /** Who does the tool called [name] on this phone: another app comes before the launcher itself. */
    private fun provided(name: String): AppTool? =
        lent().filter { it.tool.name == name }.maxByOrNull { it.on } ?: phone().map(PhoneTool::lent).filter { it.tool.name == name }.maxByOrNull { it.tool.inputs.size }

    private fun outsideTool(name: String): ServerTool? = outside().find { it.tool.name == name }

    private fun possible(allowed: Set<Access>) = phone().filter { it.needs == null || it.needs in allowed }

    /** What stands for the launcher's [own] tool: that of another app, or none when it is switched off. */
    private fun best(own: PhoneTool): Tool? = provided(own.lent.tool.name)?.takeIf(AppTool::on)?.let { if (it.isOwn) own.lent.tool else it.tool }

    /**
     * Values that another app's tool doesn't know would get lost without a word, so they are refused. When the tool is switched off, its app
     * says that and nothing else. The launcher's own phone tools check their values themselves.
     */
    private fun useOf(tool: AppTool, values: Map<String, String>): Action.UseAppTool {
        if (tool.isOwn || !tool.on) return Action.UseAppTool(tool, values)
        val inputs = tool.tool.inputs.keys
        (inputs - tool.tool.optional - values.keys).firstOrNull()?.let { throw Problem("$it is missing.") }
        (values.keys - inputs).firstOrNull()?.let { throw Problem("There is no $it here, only: ${inputs.joinToString()}.") }
        return Action.UseAppTool(tool, values)
    }

    private companion object {
        val OWN_SOURCES = mapOf(REMEMBER to MEMORY, SEARCH_KNOWLEDGE to KNOWLEDGE)

        /** Which of the launcher's own tools a small model gets. */
        val FEW = OWN_SOURCES.keys
    }
}
