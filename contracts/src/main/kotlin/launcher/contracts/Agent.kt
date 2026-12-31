package launcher.contracts

/** Someone the person made to talk to: how it should behave, what it thinks with, and what it may use. */
data class Agent(
    val id: String,
    val name: String = "Assistant",
    /** How it should talk and behave, in the person's own words. */
    val behaviour: String = "",
    /** Its model on the server. It is kept while the agent thinks [onPhone], which has one model for all. */
    val model: String = "",
    val onPhone: Boolean = false,
    /** Whether its answers have a bulb that shows how it got there. */
    val showThinking: Boolean = false,
    /** The sources of tools that it may not use: the ids of other apps, and the names of a [Domain] for the launcher's own. */
    val off: Set<String> = emptySet(),
    /** The tools of tool servers that it may use, each by [ServerTool.id]. All others are off, also those that a server gets later. */
    val outside: Set<String> = emptySet(),
) {
    val called get() = name.ifBlank { "Unnamed agent" }

    /** Who a conversation is with. What was said to an agent on the phone doesn't go to a server because the agent moves there. */
    val talker get() = if (onPhone) "$id on the phone" else id
}

/** The agent that answers. */
val Choices.agent: Agent get() = agents.find { it.id == agentId } ?: agents.first()

/** The agent on the phone that answers when the server can't, if the person chose one. */
val Choices.standIn: Agent? get() = agents.find { it.id == standInId && it.onPhone }

/** When a model on the phone does [use]. For thinking, the agents decide that. */
fun Choices.phoneFor(use: Use): PhoneUse = when {
    use != Use.CHAT -> phoneUse[use] ?: PhoneUse.NEVER
    agent.onPhone -> PhoneUse.ALWAYS
    standIn != null -> PhoneUse.WHEN_AWAY
    else -> PhoneUse.NEVER
}

/** With [agent] in place of the one with its id, or added. */
fun Choices.with(agent: Agent): Choices = copy(agents = if (agents.any { it.id == agent.id }) agents.map { if (it.id == agent.id) agent else it } else agents + agent)

/** Without [agent]. The last one stays: somebody has to answer. */
fun Choices.without(agent: Agent): Choices = if (agents.size < 2) this else agents.filter { it.id != agent.id }.let { left -> copy(agents = left, agentId = if (agentId == agent.id) left.first().id else agentId) }
