package launcher.contracts

import java.time.LocalTime

/** An app that has an icon. */
data class App(val id: String, val label: String)

/** Something an app offers when its icon is pressed long. */
data class Shortcut(val app: App, val id: String, val label: String)

/** Someone to call or write to. An empty [number] is still to be found in the contacts. [usual] when Android has it as the number to use for them. */
data class Person(val name: String, val number: String = "", val kind: String = "", val usual: Boolean = false)

/** A SIM card, by Android's number for it. */
data class Sim(val id: Int, val name: String, val roaming: Boolean = false)

/** An app that takes a message to a phone number, with the words filled in. */
enum class Messenger(val label: String, val app: String) { WHATSAPP("WhatsApp", "com.whatsapp"), WHATSAPP_BUSINESS("WhatsApp Business", "com.whatsapp.w4b"), TELEGRAM("Telegram", "org.telegram.messenger"), SIGNAL("Signal", "org.thoughtcrime.securesms") }

/** Which calls to list. */
enum class CallKind { MISSED, RECEIVED, MADE, ALL }

/** A text message or call, and the number of the SIM card it came to when that is known. */
data class Arrived(val from: String, val text: String, val at: Long, val sim: Int? = null)

/** An address or command that another app opens; [app] is the only app that may answer, or "" for any. [type] is the kind of content, and [file] the address of a file that goes with it. */
data class Link(val action: String, val address: String = "", val app: String = "", val extras: Map<String, Any> = emptyMap(), val type: String = "", val file: String = "")

/** A way to call [person] in [app], as that app put it into the contacts under [row]. [type] tells Android the kind of call. */
data class AppCall(val person: String, val app: App, val row: Long, val type: String, val video: Boolean)

/** What the contacts have about one person, in lines to read. */
data class About(val name: String, val lines: List<String>)

/** Someone who is in the contacts already and may be the same person. [has] is the number or address that they share, if any. */
data class Alike(val name: String, val has: String = "")

/** A file that the person picked or made. */
data class PickedFile(val name: String, val address: String, val type: String, val size: Long)

/** What to pick, or to make with the camera. */
enum class FileKind { FILE, PHOTO, CAMERA }

/** What a person can choose an app of their own for. */
enum class AppKind(val label: String) { MAIL("mail"), CLOCK("alarms"), MAPS("maps"), MUSIC("music"), BROWSER("web pages"), NOTES("notes") }

/** What can be remembered for one person. */
enum class Preference { NUMBER, SIM_FOR_CALLS, SIM_FOR_TEXTS, APP }

/** What goes into a form of the contacts app. */
data class ContactForm(val name: String, val number: String = "", val email: String = "")

/** A picture that goes to the AI together with a message. */
class Attachment(val name: String, val type: String, val content: ByteArray)

/** How to get to a place. */
enum class Way { DRIVE, WALK, CYCLE }

/** The keys of a headset. */
enum class MediaKey { PLAY, PAUSE, STOP, NEXT, PREVIOUS, FORWARD, BACK }

/** What has a volume of its own. */
enum class Loudness { MEDIA, RING, ALARM, CALL }

enum class RingMode { SOUND, VIBRATE, SILENT }

/** The pages of Android's settings the launcher can open. */
enum class SettingsPage { WIFI, BLUETOOTH, MOBILE_DATA, HOTSPOT, SIM_CARDS, VPN, NFC, LOCATION, FLIGHT_MODE, DISPLAY, SOUND, BATTERY, STORAGE, SECURITY, PRIVACY, ACCESSIBILITY, LANGUAGE, DATE, APPS, HOME, ASSISTANT, THIS_APP, ALL }

/** Everything the launcher can be asked to do. Whatever isn't here can't be done, whoever asks. */
sealed interface Action {
    /** What the launcher does by itself, or passes on to who does it. */
    sealed interface Own : Action

    /** What the phone does through the launcher's own phone tools. */
    sealed interface OnPhone : Action

    data class OpenApp(val app: App) : OnPhone
    data class OpenShortcut(val shortcut: Shortcut) : OnPhone

    /** Places a call. [warning] is what may keep it from working. [simSaid] is the SIM card as the person named it, and [sim] the one that was found; none leaves it to Android. */
    data class Call(val to: Person, val simSaid: String = "", val speaker: Boolean = false, val sim: Sim? = null, val warning: String = "") : OnPhone

    /** Calls through an app such as WhatsApp or Signal. [appSaid] is the app as the person named it, and [way] what was found. */
    data class CallInApp(val to: Person, val appSaid: String = "", val video: Boolean = false, val way: AppCall? = null) : OnPhone
    data object AnswerCall : OnPhone
    data object EndCall : OnPhone
    data class CallVoicemail(val simSaid: String = "", val sim: Sim? = null) : OnPhone

    /** Sends a text message, which the network counts as [parts]. [text] is what will be sent; [original] is what it says when that was translated into [language]. The SIM cards are as in [Call]. */
    data class SendText(val to: Person, val text: String, val language: String = "", val original: String = "", val simSaid: String = "", val sim: Sim? = null, val parts: Int = 1) : OnPhone

    /** Fills in a message in another app; the person presses Send there. [app] is still to be chosen when there is none. */
    data class WriteInApp(val to: Person, val app: Messenger?, val text: String, val language: String = "", val original: String = "") : OnPhone

    /** Opens the messages app with several people and the words filled in. */
    data class WriteGroup(val to: List<Person>, val text: String) : OnPhone

    /** Hands a file that the person picks to another app, where they choose who gets it. */
    data class SendFile(val kind: FileKind, val app: App, val text: String = "", val file: PickedFile? = null) : OnPhone

    /** Fills in an email in a mail app; the person presses Send there. [appSaid] is the app as the person named it, and [app] the one that was found. */
    data class WriteEmail(val to: List<Person>, val cc: List<Person>, val bcc: List<Person>, val subject: String, val text: String, val appSaid: String = "", val app: App? = null, val withFile: Boolean = false, val file: PickedFile? = null) : OnPhone
    data class ReadMail(val from: String = "") : OnPhone
    data class OpenMail(val appSaid: String = "", val app: App? = null) : OnPhone
    data class FindContact(val name: String) : OnPhone

    /** Opens the contacts app with [form] filled in. [into] is the contact that it is added to, or none for a new one. */
    data class AddContact(val form: ContactForm, val into: String = "") : OnPhone
    data class ChangeContact(val form: ContactForm) : OnPhone

    /** Remembers [value] for a person: it becomes a [Keep] once it is known what that is. */
    data class Prefer(val person: Person, val what: Preference, val value: String) : OnPhone
    data class Keep(val habit: Habit) : OnPhone
    data class Timer(val seconds: Int, val label: String = "") : OnPhone
    
    /** Rings once, or every week on [days]: 1 is Monday. */
    data class Alarm(val hour: Int, val minute: Int, val label: String = "", val days: List<Int> = emptyList()) : OnPhone

    /** Shows the way to [place], or to where [person] lives. [appSaid] is the maps app as the person named it, and [app] the one that was found. */
    data class Navigate(val place: String, val way: Way = Way.DRIVE, val person: String = "", val appSaid: String = "", val app: App? = null) : OnPhone
    data class ShowPlace(val place: String) : OnPhone
    data object WhereAmI : OnPhone
    data class Play(val what: String, val app: App? = null) : OnPhone
    data class SearchWeb(val words: String) : OnPhone
    data class PressMedia(val key: MediaKey) : OnPhone
    data object NowPlaying : OnPhone
    data object ChooseOutput : OnPhone
    data class Volume(val percent: Int, val of: Loudness = Loudness.MEDIA) : OnPhone
    data class Ring(val mode: RingMode) : OnPhone

    /** Turns the launcher's own quiet mode on, for some [minutes] or until it is turned off, or off again. */
    data class Quiet(val on: Boolean, val minutes: Int? = null) : OnPhone
    data class Rotation(val auto: Boolean) : OnPhone
    data class ScreenTimeout(val seconds: Int) : OnPhone
    data object PhoneStatus : OnPhone
    data class Brightness(val percent: Int) : OnPhone
    data class Torch(val on: Boolean) : OnPhone
    data class OpenSettings(val page: SettingsPage) : OnPhone
    data class UseTheme(val theme: Theme) : Own

    /** Chooses when the launcher says aloud who calls. */
    data class Announce(val who: SayWho) : OnPhone
    data class Translate(val text: String, val language: String) : Own
    /** [asked] when the person said that it should be remembered, and [ask] when they want to be asked before. */
    data class Remember(val note: String, val asked: Boolean = false, val ask: Boolean = false) : Own
    data class ReadTexts(val from: String = "", val words: String = "", val days: Int = 2) : OnPhone
    data class RecentCalls(val kind: CallKind = CallKind.MISSED) : OnPhone
    data class ReadNotifications(val from: String = "") : OnPhone
    data class ClearNotifications(val from: String = "") : OnPhone

    /** Answers a message through the reply box of its notification. The texts are as in [SendText]. */
    data class Reply(val to: Alert, val text: String, val language: String = "", val original: String = "") : OnPhone
    data class ReadCalendar(val days: Days) : OnPhone

    data object ListCalendars : OnPhone

    /** [said] is the calendar as the person named it, and [calendar] the one it goes to, once that is known. */
    data class AddAppointment(val what: Appointment, val said: String = "", val calendar: OwnCalendar? = null, val overlaps: List<Appointment> = emptyList()) : OnPhone
    data class FindAppointment(val words: String, val days: Days) : OnPhone
    data class FindFreeTime(val gap: Gap) : OnPhone

    /** Changes the appointment that has the name [id] in this chat. [old], [new] and how many [guests] may hear of it are found out before the yes, and so is [which] of a series. */
    data class ChangeAppointment(val id: String, val edit: Edit, val which: Which? = null, val old: Appointment? = null, val new: Appointment? = null, val guests: Int = 0, val overlaps: List<Appointment> = emptyList()) : OnPhone
    data class DeleteAppointment(val id: String, val which: Which? = null, val old: Appointment? = null, val guests: Int = 0) : OnPhone
    data class AnswerInvitation(val id: String, val going: Going, val old: Appointment? = null) : OnPhone

    /** Ends a conversation that would go on by itself. */
    data object EndConversation : Own

    /** Tells how long the timers still run that the launcher started, and when the next alarm rings. */
    data object SeeTimers : OnPhone

    /** Ends the alarm at [time] or called [label], or else the next one. */
    data class DismissAlarm(val time: LocalTime? = null, val label: String = "") : OnPhone
    data class SnoozeAlarm(val minutes: Int? = null) : OnPhone

    /** Stops the timer that was [said] by its name or length, or [all]. Before it is done, [timers] are the ones that it means. */
    data class StopTimer(val said: String = "", val all: Boolean = false, val timers: List<RunningTimer> = emptyList()) : OnPhone
    data object ShowAlarms : OnPhone

    /** Presses [button] on the notification [of], which is its name in this chat or whom it is from. */
    data class PressButton(val of: String, val button: String, val alert: Alert? = null) : OnPhone
    data class OpenNotification(val of: String, val alert: Alert? = null) : OnPhone
    data class SnoozeNotification(val of: String, val minutes: Int, val alert: Alert? = null) : OnPhone

    /** Lets the person give the AI one file or photo. Picking it is their yes. */
    data class GiveFile(val kind: FileKind, val file: PickedFile? = null) : OnPhone
    data class OpenCamera(val video: Boolean) : OnPhone
    data class CopyText(val text: String) : OnPhone
    data class SaveText(val name: String, val text: String) : OnPhone
    data class SearchMail(val wanted: MailSearch, val accountSaid: String = "") : OnPhone
    /** Tells all of the mail [id]. What it says is [text], once it is known, with [pictures] of how it looks if it needs them. */
    data class ReadWholeMail(val id: String, val text: String = "", val pictures: List<Attachment> = emptyList()) : OnPhone

    /** Sends an email through MailDaemon. With [answers], the name of a mail in this chat, it is a reply to whom that is from. [mail] is all of it, once it is known. */
    data class SendMail(val to: List<Person>, val cc: List<Person>, val bcc: List<Person>, val subject: String, val text: String, val accountSaid: String = "", val answers: String = "", val mail: NewMail? = null, val from: String = "") : OnPhone
    data class MoveMail(val id: String, val folderSaid: String, val mail: Mail? = null, val folder: MailFolder? = null) : OnPhone
    data class DeleteMail(val id: String, val alsoOnServer: Boolean = false, val mail: Mail? = null) : OnPhone
    data class ShareText(val text: String, val app: App? = null) : OnPhone
    data class OpenPage(val address: String) : OnPhone
    data class AboutApp(val app: App) : OnPhone
    data class PreferApp(val kind: AppKind, val appSaid: String) : OnPhone

    /** Looks for [words] in the person's documents, without the collections that are [off]. A [small] model on the phone gets few passages, and none from the server. What was [found] is known once it is completed. */
    data class SearchKnowledge(val words: String, val off: Set<String> = emptySet(), val small: Boolean = false, val found: List<Passage> = emptyList()) : Own

    /** Lets a model on the server have [text] and [pictures], which were read from this phone. [about] is the part of the phone they are from, and [asks] how often the person is asked about that. */
    data class TellModel(val text: String, val about: Domain?, val asks: Asks, val pictures: List<Attachment> = emptyList()) : Own

    /** Has another app on this phone do one of its tools with these [values]. */
    data class UseAppTool(val tool: AppTool, val values: Map<String, String>) : Own

    /** Has a tool server do one of its tools with these [values]. */
    data class UseServerTool(val tool: ServerTool, val values: Map<String, String>) : Own

    /** Tells an AI which tools there are for one part of the phone. */
    data class SearchTools(val domain: Domain) : Own
    data class FindApp(val words: String, val kind: AppKind? = null) : OnPhone
    data class FindAppActions(val words: String) : OnPhone
}

/** Whether an action may be done. */
sealed interface Verdict {
    data object Go : Verdict

    /** Only after the person's yes. */
    data object Ask : Verdict
    data class No(val why: String) : Verdict
}

/** Whose words are behind a wish, or taken in by a chat, each more risky than the one before: the person's own, an AI's that knows only those, a stranger's from the web, or private ones from this phone. */
enum class Whose { OWN, AI, STRANGE, PRIVATE }

/** Where the phone is: degrees, how many [metres] that may be off, and when that was. */
data class Position(val latitude: Double, val longitude: Double, val metres: Int, val at: Long)

/** A timer of the launcher for [seconds], which [ends] at that time (milliseconds). */
data class RunningTimer(val ends: Long, val seconds: Int, val label: String)

/** The tool that ends a conversation. An AI knows it without searching, and only while the conversation goes on by itself. */
const val END_CONVERSATION = "end_conversation"
