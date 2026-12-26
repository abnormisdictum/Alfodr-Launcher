package launcher.contracts

/** An app that has an icon. */
data class App(val id: String, val label: String)

/** Something an app offers when its icon is pressed long. */
data class Shortcut(val app: App, val id: String, val label: String)

/** Someone to call or write to. An empty [number] is still to be found in the contacts. [usual] when Android has it as the number to use for them. */
data class Person(val name: String, val number: String = "", val kind: String = "", val usual: Boolean = false)

/** A SIM card, by Android's number for it. */
data class Sim(val id: Int, val name: String, val roaming: Boolean = false)

/** An app that takes a message to a phone number, with the words filled in. */
enum class Messenger(val label: String, val app: String) { WHATSAPP("WhatsApp", "com.whatsapp"), WHATSAPP_BUSINESS("WhatsApp Business", "com.whatsapp.w4b"), TELEGRAM("Telegram", "org.telegram.messenger") }

/** Which calls to list. */
enum class CallKind { MISSED, RECEIVED, MADE, ALL }

/** A text message or call, and the number of the SIM card it came to when that is known. */
data class Arrived(val from: String, val text: String, val at: Long, val sim: Int? = null)

/** An address or command that another app opens; [app] is the only app that may answer, or "" for any. */
data class Link(val action: String, val address: String = "", val app: String = "", val extras: Map<String, Any> = emptyMap())

/** The pages of Android's settings the launcher can open. */
enum class SettingsPage { WIFI, BLUETOOTH, MOBILE_DATA, LOCATION, FLIGHT_MODE, DISPLAY, SOUND, BATTERY, APPS, HOME, ASSISTANT, THIS_APP, ALL }

/** Everything the launcher can be asked to do. Whatever isn't here can't be done, whoever asks. */
sealed interface Action {
    data class OpenApp(val app: App) : Action
    data class OpenShortcut(val shortcut: Shortcut) : Action

    /** Places a call. [simSaid] is the SIM card as the person named it, and [sim] the one that was found; none leaves it to Android. */
    data class Call(val to: Person, val simSaid: String = "", val speaker: Boolean = false, val sim: Sim? = null) : Action

    /** Sends a text message. [text] is what will be sent; [original] is what it says when that was translated into [language]. The SIM cards are as in [Call]. */
    data class SendText(val to: Person, val text: String, val language: String = "", val original: String = "", val simSaid: String = "", val sim: Sim? = null) : Action

    /** Fills in a message in another app; the person presses Send there. [app] is still to be chosen when there is none. */
    data class WriteInApp(val to: Person, val app: Messenger?, val text: String, val language: String = "", val original: String = "") : Action
    data class Timer(val seconds: Int, val label: String = "") : Action
    
    /** Rings once, or every week on [days]: 1 is Monday. */
    data class Alarm(val hour: Int, val minute: Int, val label: String = "", val days: List<Int> = emptyList()) : Action
    data class Navigate(val place: String) : Action
    data class Play(val what: String, val app: App? = null) : Action
    data class SearchWeb(val words: String) : Action
    data class Volume(val percent: Int) : Action
    data class Brightness(val percent: Int) : Action
    data class Torch(val on: Boolean) : Action
    data class OpenSettings(val page: SettingsPage) : Action
    data class UseTheme(val theme: Theme) : Action
    data class Translate(val text: String, val language: String) : Action
    data class Remember(val note: String) : Action
    data class ReadTexts(val from: String = "") : Action
    data class RecentCalls(val kind: CallKind = CallKind.MISSED) : Action
    data class ReadNotifications(val from: String = "") : Action
    data class ClearNotifications(val from: String = "") : Action

    /** Answers a message through the reply box of its notification. The texts are as in [SendText]. */
    data class Reply(val to: Alert, val text: String, val language: String = "", val original: String = "") : Action
    data class ReadCalendar(val days: Days) : Action

    data object ListCalendars : Action

    /** [said] is the calendar as the person named it, and [calendar] the one it goes to, once that is known. */
    data class AddAppointment(val what: Appointment, val said: String = "", val calendar: OwnCalendar? = null) : Action
    data class SearchKnowledge(val words: String) : Action

    /** Gives [text] to the person's agent in its [chat] on the server, where it can search and use files. [about] is the part of the phone that [text] was read from, and [asks] how often the person is asked about that. */
    data class AskAgent(val chat: String, val text: String, val about: Domain? = null, val asks: Asks = Asks.ONCE_PER_PART) : Action

    /** Tells an AI which tools there are for one part of the phone. */
    data class SearchTools(val domain: Domain) : Action
    data class FindApp(val words: String) : Action
    data class FindAppActions(val words: String) : Action
}

/** Whether an action may be done. */
sealed interface Verdict {
    data object Go : Verdict

    /** Only after the person's yes. */
    data object Ask : Verdict
    data class No(val why: String) : Verdict
}

/** Whose words a chat has taken in: only the person's own, a stranger's from the web, or private ones from this phone. */
enum class Whose { OWN, STRANGE, PRIVATE }

/** Where the phone is: degrees, how many [metres] that may be off, and when that was. */
data class Position(val latitude: Double, val longitude: Double, val metres: Int, val at: Long)
