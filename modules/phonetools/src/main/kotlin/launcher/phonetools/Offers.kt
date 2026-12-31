package launcher.phonetools

import java.time.LocalDate
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.App
import launcher.contracts.AppTool
import launcher.contracts.PhoneTool
import launcher.contracts.Problem
import launcher.contracts.Shortcut

/** Every tool that the launcher itself has for this phone. Of two with one name, the one with more inputs can do more, and stands for both. */
internal class Offers(private val apps: () -> List<App>, private val shortcuts: () -> List<Shortcut>, private val today: () -> LocalDate) {
    private val offers = PHONE_TOOLS + MESSAGE_TOOLS + EMAIL_TOOLS + CONTACT_TOOLS + CALENDAR_TOOLS + CLOCK_TOOLS + NOTIFICATION_TOOLS + APP_TOOLS + MEDIA_TOOLS + PLACE_TOOLS + DEVICE_TOOLS + FILE_TOOLS + WEB_TOOLS

    /** All tools, where those that need something [off] are switched off. */
    fun all(off: Set<Access>): List<PhoneTool> = offers.map { offer ->
        // Each answer tells whose words are in it, so "looks" says nothing here.
        val lent = AppTool(HERE, "", offer.tool, offer.tool.about.removeSuffix("."), offer.domain, looks = false, asks = true, on = offer.needs == null || offer.needs !in off)
        PhoneTool(lent, offer.needs, offer.basic, offer.listed, few = offer.basic && offer.tool.name in FEW)
    }

    fun needs(name: String): Access? = called(name).needs

    /** The action that the tool called [name] stands for with these [values]; a [Problem] tells the AI what is wrong with them. */
    fun action(name: String, values: Map<String, String>): Action.OnPhone = called(name).action(Wish(values, apps(), shortcuts(), today()))

    private fun called(name: String) = offers.filter { it.tool.name == name }.maxByOrNull { it.tool.inputs.size } ?: throw Problem("There is no tool $name.")

    private companion object {
        val HERE = App("", "The launcher")
        val FEW = setOf("call", "send_message", "open_app", "set_timer", "set_alarm", "navigate", "play", "read_messages", "read_notifications", "phone_setting", "read_calendar", "add_to_calendar")
    }
}

/** What the model calls a shortcut by. */
internal fun idOf(shortcut: Shortcut) = shortcut.app.id + "/" + shortcut.id
