package launcher.phonetools

import java.time.LocalDate
import launcher.contracts.Action
import launcher.contracts.Alert
import launcher.contracts.App
import launcher.contracts.Blank
import launcher.contracts.Command
import launcher.contracts.Meant
import launcher.contracts.Messenger
import launcher.contracts.Person
import launcher.contracts.SettingsPage
import launcher.contracts.Theme

/** Turns what a fixed phrase came to into an action, without any AI. Values that make no sense give null, so that another phrase or the AI gets its turn. */
internal class Commands(private val apps: () -> List<App>, private val today: () -> LocalDate) {

    fun read(meant: Meant): Action? = Values(meant.values).run {
        when (meant.command) {
            Command.CALL -> person()?.let { Action.Call(it) }
            Command.TEXT -> person()?.let { to -> message()?.let { Action.SendText(to, it, text(Blank.LANGUAGE)) } }
            Command.WHATSAPP -> person()?.let { to -> message()?.let { Action.WriteInApp(to, Messenger.WHATSAPP, it, text(Blank.LANGUAGE)) } }
            Command.REPLY -> person()?.let { to -> message()?.let { Action.Reply(Alert(to.name), it, text(Blank.LANGUAGE)) } }
            Command.MISSED_CALLS -> Action.RecentCalls()
            Command.TIMER -> onlySeconds(text(Blank.LENGTH))?.let { length -> optional(Blank.NAME)?.let { Action.Timer(length, it.replaceFirstChar(Char::uppercase)) } }
            Command.STOP_TIMER -> optional(Blank.TIMER)?.let(::stopTimer)
            Command.SEE_TIMERS -> Action.SeeTimers
            Command.ALARM -> onlyTimeOfDay(text(Blank.TIME))?.let { (hour, minute) -> Action.Alarm(hour, minute) }
            Command.CALENDAR -> days(text(Blank.DAY).ifEmpty { "today" }, today())?.let(Action::ReadCalendar)
            Command.READ_NOTIFICATIONS -> optional(Blank.SENDER)?.let(Action::ReadNotifications)
            Command.CLEAR_NOTIFICATIONS -> optional(Blank.SENDER)?.let(Action::ClearNotifications)
            Command.VOLUME -> percent()?.let { Action.Volume(it) }
            Command.TORCH -> ON_OFF[text(Blank.SWITCH).lowercase()]?.let(Action::Torch)
            Command.OPEN_APP -> app()?.let(Action::OpenApp)
            Command.SETTINGS -> PAGES[plain(text(Blank.SETTING))]?.let(Action::OpenSettings)
            Command.THEME -> THEMES[plain(text(Blank.THEME))]?.let(Action::UseTheme)
            Command.PLAY -> one(Blank.MUSIC)?.let { what -> if (text(Blank.APP).isEmpty()) Action.Play(what) else app()?.let { Action.Play(what, it) } }
            Command.NAVIGATE -> one(Blank.PLACE)?.let { Action.Navigate(it) }
            Command.TRANSLATE -> text(Blank.WORDS).trim(' ', '\'', '"', '“', '”').ifEmpty { null }?.let { Action.Translate(it, text(Blank.LANGUAGE).replaceFirstChar(Char::uppercase)) }
            Command.END -> Action.EndConversation
        }
    }

    /** What the blanks of a phrase held. */
    private inner class Values(private val values: Map<Blank, String>) {
        fun text(blank: Blank): String = values[blank]?.trim().orEmpty()

        /** What the [blank] holds, or null when that is more than one thing: such a wish needs the AI. */
        fun optional(blank: Blank): String? = text(blank).takeUnless(TWO_THINGS::containsMatchIn)

        fun one(blank: Blank): String? = optional(blank)?.ifEmpty { null }

        fun person(): Person? = one(Blank.PERSON)?.takeUnless(OPEN_NAME::containsMatchIn)?.let { Person(it) }

        fun message(): String? = text(Blank.MESSAGE).replaceFirstChar(Char::uppercase).ifEmpty { null }

        fun app(): App? = one(Blank.APP)?.let { bestNamed(it, apps(), App::label) }

        fun percent(): Int? = withDigits(text(Blank.NUMBER)).removeSuffix("%").removeSuffix("percent").trim().toIntOrNull()?.takeIf { it in 0..100 }
    }

    private companion object {
        val TWO_THINGS = Regex("(?i)\\b(and|then)\\b")

        /** Only the AI knows from the conversation who that is. */
        val OPEN_NAME = Regex("(?i)\\b(her|him|them|me|us|again|back)\\b")
        val ON_OFF = mapOf("on" to true, "off" to false)
        val THEMES = mapOf("light" to Theme.LIGHT, "dark" to Theme.DARK, "black" to Theme.BLACK, "high contrast" to Theme.HIGH_CONTRAST, "wallpaper" to Theme.WALLPAPER, "wallpaper colours" to Theme.WALLPAPER, "wallpaper colors" to Theme.WALLPAPER)
        val PAGES = mapOf(
            "wifi" to SettingsPage.WIFI, "wi fi" to SettingsPage.WIFI, "bluetooth" to SettingsPage.BLUETOOTH, "mobile data" to SettingsPage.MOBILE_DATA,
            "location" to SettingsPage.LOCATION, "flight mode" to SettingsPage.FLIGHT_MODE, "airplane mode" to SettingsPage.FLIGHT_MODE,
            "display" to SettingsPage.DISPLAY, "sound" to SettingsPage.SOUND, "battery" to SettingsPage.BATTERY, "app" to SettingsPage.APPS, "phone" to SettingsPage.ALL, "android" to SettingsPage.ALL,
        )
    }
}
