package launcher.catalogue

import java.time.LocalDate
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.App
import launcher.contracts.AppKind
import launcher.contracts.AppTool
import launcher.contracts.Domain
import launcher.contracts.KNOWLEDGE
import launcher.contracts.Link
import launcher.contracts.MEMORY
import launcher.contracts.Meant
import launcher.contracts.Problem
import launcher.contracts.ServerTool
import launcher.contracts.Shortcut
import launcher.contracts.Tool
import launcher.contracts.ToolCall

/** Everything the launcher can be asked to do, and which of it fits what someone said. It only knows the actions; others do them. A tool that another app has [lent] takes the place of the launcher's own with the same name, also when it was switched off there. */
class Catalogue(private val apps: () -> List<App>, today: () -> LocalDate = LocalDate::now, private val lent: () -> List<AppTool> = { emptyList() }, private val outside: () -> List<ServerTool> = { emptyList() }, private val shortcuts: () -> List<Shortcut>) {
    private val commands = Commands(apps, today)
    private val offers = Tools(apps, shortcuts, today)

    /** What an AI model may ask for with the access that is [allowed]: less when it is a [small] one, and more in the domains it has [found], but nothing from a source that is [off]. */
    fun tools(small: Boolean, allowed: Set<Access>, found: Set<Domain> = emptySet(), off: Set<String> = emptySet()): List<Tool> =
        (if (small) offers.few(allowed).mapNotNull(::best) else (found.flatMap { tools(it, allowed) } + offers.basic(allowed).mapNotNull(::best)).distinctBy(Tool::name)).filter { sourceOf(it.name) !in off }

    /** What an AI may ask for besides, while a conversation goes on by itself. */
    fun endingTool(): Tool = ENDING_TOOL.tool

    /** What there is for one part of the phone, without the sources that are [off]. */
    fun tools(domain: Domain, allowed: Set<Access>, off: Set<String> = emptySet()): List<Tool> = (offers.of(domain, allowed).mapNotNull(::best) + lent().filter { it.domain == domain && it.on }.map(AppTool::tool)).distinctBy(Tool::name).filter { sourceOf(it.name) !in off }

    /** The tools of tool servers that an agent has [allowed], each by its id. */
    fun outsideTools(allowed: Set<String>): List<Tool> = outside().filter { it.id in allowed }.map(ServerTool::tool)

    /** The tool of a tool server that an AI knows by this [name], if it is one. */
    fun outsideTool(name: String): ServerTool? = outside().find { it.tool.name == name }

    /** Where the tool called [name] comes from: the id of the app that lends it, or the name of the launcher's own domain. Null for what belongs to neither a part of the phone, nor the memory, nor Knowledge. */
    fun sourceOf(name: String): String? = lentAs(name)?.app?.id ?: offers.domainOf(name)?.name ?: OWN_SOURCES[name]

    /** The part of the phone that [call] is about, if any. */
    fun domainOf(call: ToolCall): Domain? = lentAs(call.tool)?.domain ?: offers.domainOf(call.tool)

    /** The action that a fixed phrase asks for, or null when what was said in it makes no sense for that. */
    fun command(meant: Meant): Action? = commands.read(meant)

    /** The action a model asks for. */
    fun action(call: ToolCall): Action = lentAs(call.tool)?.let { useOf(it, call.values) } ?: outsideTool(call.tool)?.let { Action.UseServerTool(it, call.values) } ?: offers.action(call)

    /** What stands for the launcher's [own] tool: that of another app, or none when it is switched off there. */
    private fun best(own: Tool): Tool? { val lent = lentAs(own.name) ?: return own; return lent.tool.takeIf { lent.on } }

    private fun lentAs(name: String): AppTool? = lent().filter { it.tool.name == name }.maxByOrNull { it.on }

    /** Values that the tool doesn't know would get lost without a word, so they are refused. When the tool is switched off, its app says that and nothing else. */
    private fun useOf(lent: AppTool, values: Map<String, String>): Action {
        if (!lent.on) return Action.UseAppTool(lent, values)
        val inputs = lent.tool.inputs.keys
        (inputs - lent.tool.optional - values.keys).firstOrNull()?.let { throw Problem("$it is missing.") }
        (values.keys - inputs).firstOrNull()?.let { throw Problem("There is no $it here, only: ${inputs.joinToString()}.") }
        return Action.UseAppTool(lent, values)
    }

    fun link(action: Action): Link? = linkFor(action, apps())

    /** The link that every app for [kind] opens. */
    fun sample(kind: AppKind): Link = sampleOf(kind)

    /** The app actions that fit [words] best, one per line with the id to run it by. */
    fun find(words: String): String {
        val wanted = plain(words).split(' ').toSet()
        val fitting = shortcuts().map { it to fit(it, wanted) }.filter { it.second > 0 }.sortedByDescending { it.second }.take(MOST_FOUND)
        return if (fitting.isEmpty()) "No app action fits. You can still open an app." else fitting.joinToString("\n") { (shortcut, _) -> "${idOf(shortcut)}: ${shortcut.label} (${shortcut.app.label})" }
    }

    /** The installed apps with [words] in their name. */
    fun findApp(words: String): String {
        val wanted = plain(words)
        return apps().map(App::label).filter { wanted in plain(it) }.distinct().take(MOST_FOUND).joinToString("\n").ifEmpty { "No installed app has that in its name." }
    }

    /** How many of the [wanted] words are in the shortcut's name or its app's. */
    private fun fit(shortcut: Shortcut, wanted: Set<String>) = plain(shortcut.label + " " + shortcut.app.label).split(' ').toSet().count { it in wanted }

    private companion object {
        const val MOST_FOUND = 12
        val OWN_SOURCES = mapOf(REMEMBER to MEMORY, SEARCH_KNOWLEDGE to KNOWLEDGE)
    }
}
