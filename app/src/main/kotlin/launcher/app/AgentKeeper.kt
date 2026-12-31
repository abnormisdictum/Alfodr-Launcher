package launcher.app

import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import launcher.contracts.Agent
import launcher.contracts.View
import launcher.contracts.agent
import launcher.contracts.with
import launcher.contracts.without

/** Makes, changes and removes the agents, and has one of them answer. */
class AgentKeeper(private val upkeep: Upkeep, private val view: MutableStateFlow<View>) {

    /** Shows [agent], or a new one, which is only kept once the person changes something about it. */
    fun open(agent: Agent?) = show(agent ?: Agent(UUID.randomUUID().toString(), name = "", model = view.value.choices.agent.model))

    fun choose(agent: Agent) { upkeep.choose { it.copy(agentId = agent.id) } }

    fun keep(agent: Agent) {
        upkeep.choose { it.with(agent) }
        show(agent)
    }

    fun drop(agent: Agent) { upkeep.choose { it.without(agent) } }

    private fun show(agent: Agent) = view.update { it.copy(agent = agent) }
}
