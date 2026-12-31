package launcher.contracts

/** One thing that the agents know about the person. */
data class Note(
    val id: String,
    val text: String,
    val at: Long,
    val source: Source,
    /** What it said before the person changed it last. */
    val before: String = "",
    /** The id of the one agent that may know it; empty for all. */
    val onlyFor: String = "",
)

/** Where a [Note] came from: the person asked for it, an agent chose to keep it, the person wrote it, or the server had it. */
enum class Source { ASKED, CHAT, WRITTEN, SERVER }

/** What happens when an agent wants to remember something. */
enum class Learns { TELL, ASK, WHEN_ASKED }

/** The memory as a source of tools, for [Agent.off]. */
const val MEMORY = "memory"

/** What [agent] may not use, also because the person keeps no memory at all. */
fun Choices.offFor(agent: Agent): Set<String> = if (keepsMemory) agent.off else agent.off + MEMORY
