package launcher.contracts

enum class Page { SETUP, HOME, DRAWER, SETTINGS, SERVER, TALKING, ACCESS, THEME, BACKGROUND, DRAWER_STYLE, AGENTS, AGENT, AGENT_TOOLS, AGENT_SERVER, TOOL_SERVERS, TOOL_SERVER, EDIT_SERVER, SERVER_TOOLS, MEMORY, NOTE, MEMORY_SETTINGS, KNOWLEDGE, COLLECTION, DOCUMENT, WEB_PAGE, KNOWLEDGE_SETTINGS, SEARCH_MODEL, AGENT_KNOWLEDGE, AUTOMATIONS, AUTOMATION, AUTOMATION_TIME, AUTOMATION_TOOLS, RUNS, ALLOWED, WAKE, WIDGETS, ADD_WIDGET, CONNECTIONS, CHATS, CALENDARS, HABITS, HOME_APP, LOG, UPDATES, PHRASES, COMMAND, PHRASE, CALLS }

/** A question on the screen that waits for the person. */
sealed interface Card {
    /** [details] are label and value pairs, shown exactly as they will be used. */
    data class Confirm(val title: String, val details: List<Pair<String, String>>, val yes: String, val no: String) : Card
    
    /** [canKeep] when the answer may hold from now on. */
    data class Choose(val title: String, val options: List<String>, val canKeep: Boolean = false) : Card
}

/** How checking the server went, while its page is open. */
data class ServerCheck(val busy: Boolean = false, val models: List<Model> = emptyList(), val voices: List<ServerVoice> = emptyList(), val problem: String = "")

/** Everything there is to draw. */
data class View(
    val page: Page = Page.HOME,
    val lines: List<Line> = emptyList(),
    val writing: String = "",
    val doing: String = "",
    /** What the AI has thought so far about the request going on, if the person wants to see that. */
    val thinking: List<Thought> = emptyList(),
    val listening: Boolean = false,
    val loudness: Float = 0f,
    val notice: String = "",
    val card: Card? = null,
    /** Who calls now, if the launcher may say so. */
    val ringing: Ringing? = null,
    val apps: List<App> = emptyList(),
    val menu: AppMenu? = null,
    val widgetOffers: List<WidgetOffer> = emptyList(),
    val choices: Choices = Choices(),
    val check: ServerCheck = ServerCheck(),
    val visits: List<Visit> = emptyList(),
    val granted: Set<Access> = emptySet(),
    val offered: Set<Access> = Access.entries.toSet(),
    val isHome: Boolean = false,
    val isAssistant: Boolean = false,
    /** Whether the launcher is on the screen, and whether the phone is unlocked and in use. */
    val onScreen: Boolean = false,
    val awake: Boolean = true,
    /** Whether the assistant floats over another app, and on which side. */
    val bubble: Boolean = false,
    val bubbleLeft: Boolean = false,
    val broken: List<String> = emptyList(),
    val offline: Offline = Offline(),
    val calendars: List<OwnCalendar> = emptyList(),
    /** A newer version of the launcher, while the person is asked about it. */
    val update: Update? = null,
    val phraseDesk: PhraseDesk = PhraseDesk(),
    /** The agent whose pages are open, and the other apps that have tools for it. */
    val agent: Agent? = null,
    val lenders: List<App> = emptyList(),
    /** What the tool servers lend, as of the last time they were asked. The one whose pages are open, and whether one is being asked now. */
    val serverTools: List<ServerTool> = emptyList(),
    val toolServer: ToolServer? = null,
    val reaching: Boolean = false,
    /** What the agents remember, the latest first; the one that is open; and the one that was learned in the latest request. */
    val notes: List<Note> = emptyList(),
    val note: Note? = null,
    val learned: Note? = null,
    /** What agents do by themselves, the first to run first; the one that is open; and the name of the one that runs now. */
    val automations: List<Automation> = emptyList(),
    val automation: Automation? = null,
    val running: String = "",
    /** What waits for the person's yes, what the automations did, and what agents may do without asking, each the latest first. */
    val requests: List<Request> = emptyList(),
    val runs: List<Run> = emptyList(),
    val allowed: List<Allowed> = emptyList(),
    /** The collections of documents on this phone, and the names of those on the server; null while it can't be asked. */
    val collections: List<DocumentCollection> = emptyList(),
    val serverCollections: List<String>? = null,
    /** The collection that is open with its [documents], and the one of these that is open. */
    val collection: DocumentCollection? = null,
    val documents: List<Document> = emptyList(),
    val document: OpenDocument? = null,
    /** What is being fetched or read to become a document; empty when nothing is. */
    val adding: String = "",
    /** How far the search model is with the documents; null while they are found by their words only. */
    val reading: Reading? = null,
    /** What an agent found in documents on this phone for the latest request. */
    val found: List<Passage> = emptyList(),
    /** The debug log, while its page is open. */
    val log: String = "",
)

/** What a long press on an app's icon shows. */
data class AppMenu(val app: App, val shortcuts: List<Shortcut>, val pinned: Boolean)

/** Everything the person can do on the screen. */
sealed interface Event {
    data class Ask(val words: String) : Event
    data object Speak : Event
    data object DoneSpeaking : Event
    data object Stop : Event
    data class Answer(val yes: Boolean) : Event
    data class Pick(val choice: Choice) : Event
    data class Go(val page: Page) : Event

    /** Answers the call that rings. */
    data class AnswerRing(val answer: CallAnswer) : Event
    data class Announce(val who: SayWho) : Event
    data object NewChat : Event
    data object CloseBubble : Event

    /** From the bubble to the whole launcher. */
    data object ComeBack : Event
    data object ReadNotice : Event
    data class Open(val app: App) : Event
    data class LongPress(val app: App) : Event
    data object CloseMenu : Event
    data class OpenShortcut(val shortcut: Shortcut) : Event
    data class Pin(val app: App, val on: Boolean) : Event
    data class AboutApp(val app: App) : Event
    data class AddWidget(val offer: WidgetOffer) : Event
    data class RemoveWidget(val widget: PlacedWidget) : Event
    data object PickBackground : Event
    data object DropBackground : Event
    data class Connect(val server: Server) : Event
    data class Choose(val choices: Choices) : Event
    data object TryVoice : Event

    /** Has [agent] answer from now on. */
    data class ChooseAgent(val agent: Agent) : Event

    /** Opens the page of [agent], or of a new one. */
    data class OpenAgent(val agent: Agent? = null) : Event

    /** Keeps [agent] as it is now, also when it is new. */
    data class KeepAgent(val agent: Agent) : Event
    data class DropAgent(val agent: Agent) : Event

    /** Opens the page of [server], or one to add a new one. */
    data class OpenToolServer(val server: ToolServer? = null) : Event

    /** Asks [server] for its tools, and keeps it as it is now once it has told them. */
    data class ReachToolServer(val server: ToolServer) : Event

    /** Keeps [server] as it is now, without asking it anything. */
    data class KeepToolServer(val server: ToolServer) : Event
    data class DropToolServer(val server: ToolServer) : Event

    /** Opens [automation], or a new one. */
    data class OpenAutomation(val automation: Automation? = null) : Event

    /** Shows [automation] as the person is changing it. It is only kept with [KeepAutomation]. */
    data class EditAutomation(val automation: Automation) : Event
    data class KeepAutomation(val automation: Automation) : Event
    data class DropAutomation(val automation: Automation) : Event

    /** Runs [automation] now, as it is. */
    data class TryAutomation(val automation: Automation) : Event
    data class RunAutomations(val on: Boolean) : Event

    /** Answers the request with this [id]. */
    data class AnswerRequest(val id: String, val reply: Reply) : Event
    data object ClearRuns : Event
    data class Disallow(val allowed: Allowed) : Event
    data object DisallowAll : Event

    /** Opens [note] to change it, or an empty one. */
    data class OpenNote(val note: Note? = null) : Event
    data class KeepNote(val note: Note) : Event
    data class DropNote(val note: Note) : Event
    data class SyncMemory(val on: Boolean) : Event
    data object ExportMemory : Event
    data object ClearMemory : Event
    data class NewCollection(val name: String) : Event
    data class OpenCollection(val collection: DocumentCollection) : Event
    data class RenameCollection(val collection: DocumentCollection, val name: String) : Event
    data class DropCollection(val collection: DocumentCollection) : Event

    /** Opens the document with this [id], or an empty note in the collection that is open. */
    data class ShowDocument(val id: String? = null) : Event
    data class KeepDocument(val document: Document, val text: String) : Event
    data class DropDocument(val document: Document) : Event

    /** Lets the person pick a file for the collection that is open, or in place of [document]. */
    data class AddFile(val document: Document? = null) : Event

    /** Fetches the web page at [address] once, and keeps its text in the [collection] with this id. */
    data class AddPage(val address: String, val collection: String) : Event

    /** Fetches the web page that [document] came from, and keeps its text as it is now. */
    data class FetchAgain(val document: Document) : Event

    /** Also finds documents by their meaning from now on, or by their words only. */
    data class FindMeaning(val on: Boolean) : Event

    /** Has [model] on the server read all documents, or the model on this phone when there is none. */
    data class LetRead(val model: String?) : Event

    /** Has the search model read all documents anew. */
    data object ReadAgain : Event
    data object ClearKnowledge : Event
    data class Allow(val access: Access, val on: Boolean = true) : Event
    data class OpenSettings(val page: SettingsPage) : Event
    data object BecomeHome : Event
    data class Fetch(val offer: Offer) : Event
    data class StopFetch(val offer: Offer) : Event
    data object PickModel : Event
    data class Drop(val use: Use) : Event
    /** What would these [words] do, and is this [phrase] any good? Both only while the person writes. */
    data class TryWords(val words: String) : Event
    data class CheckPhrase(val phrase: Phrase) : Event
    data class OpenCommand(val command: Command) : Event

    /** Opens [phrase] to change it, or a new one for [command], or for any when there is none. */
    data class OpenPhrase(val command: Command?, val phrase: Phrase? = null) : Event

    /** Keeps [phrase] in place of the one that is open. */
    data class SavePhrase(val phrase: Phrase) : Event
    data class DropPhrase(val phrase: Phrase) : Event
    data class ResetCommand(val command: Command) : Event
    data object ShareLog : Event
    data object ClearLog : Event
    data object LookForUpdate : Event
    data object TakeUpdate : Event

    /** Not now: also stops one that is on its way. */
    data object LeaveUpdate : Event
    data class TryAgain(val module: String) : Event
}
