package launcher.catalogue

import java.time.LocalDate
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.App
import launcher.contracts.Domain
import launcher.contracts.Problem
import launcher.contracts.Shortcut
import launcher.contracts.Tool
import launcher.contracts.ToolCall

/** Everything an AI may ask for. Of two tools with one name, the one in a domain can do more, and stands for both. */
internal class Tools(private val apps: () -> List<App>, private val shortcuts: () -> List<Shortcut>, private val today: () -> LocalDate) {
    private val offers = PHONE_TOOLS + MESSAGE_TOOLS + EMAIL_TOOLS + CONTACT_TOOLS + CALENDAR_TOOLS + CLOCK_TOOLS + NOTIFICATION_TOOLS + APP_TOOLS + MEDIA_TOOLS + PLACE_TOOLS + DEVICE_TOOLS + FILE_TOOLS + OWN_TOOLS + ENDING_TOOL

    /** What a model gets without searching. */
    fun basic(allowed: Set<Access>): List<Tool> = possible(allowed).filter(Offer::basic).map(Offer::tool)

    /** The few that a small model on the phone chooses well from, and that need no server. */
    fun few(allowed: Set<Access>): List<Tool> = basic(allowed).filter { it.name in FEW }

    fun of(domain: Domain, allowed: Set<Access>): List<Tool> = possible(allowed).filter { it.domain == domain }.map(Offer::tool)

    /** The part of the phone that the tool called [name] is about, if any. */
    fun domainOf(name: String): Domain? = offers.find { it.tool.name == name && it.domain != null }?.domain ?: SAME[name]

    /** The action that [call] asks for; a [Problem] tells the AI what is wrong with it. */
    fun action(call: ToolCall): Action {
        areaNamed(call.tool)?.let { return Action.SearchTools(it) }
        val offer = offers.filter { it.tool.name == call.tool }.maxByOrNull { it.tool.inputs.size } ?: throw Problem("There is no tool ${call.tool}. First open a part of the phone: ${listed<Domain>()}.")
        return offer.action(Wish(call.values, apps(), shortcuts(), today()))
    }

    private fun possible(allowed: Set<Access>) = offers.filter { it.needs == null || it.needs in allowed }

    private companion object {
        val FEW = setOf("call", "send_message", "open_app", "set_timer", "set_alarm", "navigate", "play", "read_messages", "read_notifications", "phone_setting", "read_calendar", "add_to_calendar")

        /** Basic tools that have another name in their domain. */
        val SAME = mapOf("missed_calls" to Domain.CALLS, "read_messages" to Domain.MESSAGES, "send_message" to Domain.MESSAGES, "add_to_calendar" to Domain.CALENDAR, "phone_setting" to Domain.DEVICE)
    }
}

/** The part of the phone called [name], which is all that an agent needs to open it. Calls were called "phone" before version 0.2.2. */
internal fun areaNamed(name: String): Domain? = if (name == "phone") Domain.CALLS else Domain.entries.find { it.name.equals(name, ignoreCase = true) }

/** What the model calls a shortcut by. */
internal fun idOf(shortcut: Shortcut) = shortcut.app.id + "/" + shortcut.id
