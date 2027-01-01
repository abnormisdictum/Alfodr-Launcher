package launcher.catalogue

import launcher.contracts.Action
import launcher.contracts.Domain
import launcher.contracts.END_CONVERSATION
import launcher.contracts.Problem
import launcher.contracts.Tool
import launcher.contracts.ToolCall

/** The tool that adds to the memory. */
internal const val REMEMBER = "remember"

/** The tool that looks into the person's documents. */
internal const val SEARCH_KNOWLEDGE = "search_knowledge"

/** The one tool that an AI needs to find all others. */
private const val SEARCH = "search_phone_tools"

private const val TRANSLATE = "translate"

private val DOMAINS = Domain.entries.joinToString { it.name.lowercase() }

/** What only the launcher itself does. */
internal val OWN_TOOLS = listOf(
    Tool(SEARCH_KNOWLEDGE, "Search the user's own documents. Use it for questions about their life, home and papers.", mapOf("words" to "key words, such as: washing machine warranty")),
    Tool(TRANSLATE, "Translate text and show it to the user.", mapOf("text" to "", "language" to "to translate into, in English")),
    Tool(REMEMBER, "Remember something about the user for later chats.", mapOf("note" to "One short sentence")),
    Tool(SEARCH, "Get more tools for one part of the phone. Use it when no other tool fits.", mapOf("domain" to DOMAINS)),
)

/** Offered apart from all others, as it only makes sense while a conversation goes on by itself. */
internal val ENDING_TOOL = Tool(END_CONVERSATION, "End this conversation once the user wants to, and say a short goodbye.")

/** The action that [call] asks for; a [Problem] tells the AI what is wrong with it. */
internal fun ownAction(call: ToolCall): Action.Own {
    fun need(name: String) = call.values[name]?.trim().orEmpty().ifEmpty { throw Problem("$name is missing.") }
    return when (call.tool) {
        SEARCH_KNOWLEDGE -> Action.SearchKnowledge(need("words"))
        TRANSLATE -> Action.Translate(need("text"), need("language"))
        REMEMBER -> Action.Remember(need("note"))
        SEARCH -> Action.SearchTools(Domain.entries.find { it.name.equals(need("domain"), ignoreCase = true) } ?: throw Problem("domain must be one of $DOMAINS."))
        END_CONVERSATION -> Action.EndConversation
        else -> throw Problem("There is no tool ${call.tool}. $SEARCH gives you the tools for one part of the phone: $DOMAINS.")
    }
}
