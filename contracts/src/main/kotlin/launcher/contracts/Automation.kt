package launcher.contracts

/** What starts an automation. So far that is only a time. */
sealed interface Trigger

/** At [hour]:[minute] on these [days], where 1 is Monday. Without any day it is once, the next time that the clock shows it. */
data class AtTime(val hour: Int, val minute: Int, val days: Set<Int> = emptySet()) : Trigger

/** What happens to an automation whose time comes while the phone is locked. Other apps and the phone's own tools stay shut then, so one that runs all the same has only its tool servers. */
enum class WhenLocked { WAIT, RUN, SKIP }

/** How the person hears what came of an automation. It is in the list of what they did in any case. */
enum class Tells { NOTICE, ALOUD_TOO, NOTHING }

/** Something that an agent does by itself. It may [use] only these: the ids of other apps, the names of a [Domain] for the launcher's own tools, and tools of tool servers by [ServerTool.id]. */
data class Automation(
    val id: String,
    val name: String = "",
    val trigger: Trigger = AtTime(7, 30, setOf(1, 2, 3, 4, 5)),
    /** Who does it, by [Agent.id], and what, in the person's own words. */
    val agent: String = "",
    val wish: String = "",
    val use: Set<String> = emptySet(),
    val tells: Tells = Tells.NOTICE,
    val whenLocked: WhenLocked = WhenLocked.WAIT,
    val on: Boolean = false,
    /** When it runs next, in milliseconds. */
    val next: Long = 0,
) {
    val called get() = name.ifBlank { "Unnamed automation" }
}

/** Whom or what an action is about: [id] tells it from all others, and [name] is for the person. */
data class Target(val id: String, val name: String)

/**
 * Something that an [agent] wants and that needs a yes: the tool and values of its [call], and who does that, as [source]. The person
 * sees the [card]. Without a [target] it can't be allowed for always. It either only [looks] or changes something, as far as that is known.
 */
data class Asked(val agent: String, val call: ToolCall, val source: String, val title: String, val card: Card.Confirm, val target: Target? = null, val looks: Boolean = false)

/** An action that an [agent] may do without asking: one [tool] of one [source], for one [target]. [title] is what the tool does. */
data class Allowed(val agent: String, val source: String, val tool: String, val target: Target, val title: String, val at: Long) {
    fun covers(asked: Asked) = agent == asked.agent && source == asked.source && tool == asked.call.tool && target.id == asked.target?.id
}

/** The question of an [automation], by its name, that waits for the person since [at]. */
data class Request(val id: String, val automation: String, val asked: Asked, val at: Long)

/** What the person says to a [Request]. */
enum class Reply { ONCE, ALWAYS, NO }

/** What an [automation] did at [at]: who did it, what came of it, and the titles of the tools that it used. */
data class Run(val automation: String, val agent: String, val at: Long, val text: String, val tools: List<String> = emptyList(), val failed: Boolean = false)
