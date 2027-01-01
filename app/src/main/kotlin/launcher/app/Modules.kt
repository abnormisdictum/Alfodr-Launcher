package launcher.app

import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import launcher.apptools.AppNews
import launcher.apptools.AppTools
import launcher.assistant.Assistant
import launcher.backend.Library
import launcher.backend.Models
import launcher.backend.ServerMind
import launcher.backend.ServerReader
import launcher.background.Background
import launcher.briefing.Briefing
import launcher.bubble.Bubble
import launcher.calendar.PhoneCalendar
import launcher.calls.Calls
import launcher.catalogue.Catalogue
import launcher.chats.Chats
import launcher.chooser.Chooser
import launcher.clock.Clock
import launcher.communication.Communication
import launcher.connection.ConnectionManager
import launcher.contacts.Contacts
import launcher.contracts.Access
import launcher.contracts.AppTool
import launcher.contracts.Event
import launcher.contracts.Mind
import launcher.contracts.PhoneTool
import launcher.contracts.PhoneUse
import launcher.contracts.Problem
import launcher.contracts.Reader
import launcher.contracts.Refused
import launcher.contracts.ServerReply
import launcher.contracts.ServerTool
import launcher.contracts.ServerWire
import launcher.contracts.Shortcut
import launcher.contracts.ToolServer
import launcher.contracts.Use
import launcher.contracts.View
import launcher.contracts.WebRequest
import launcher.contracts.Wire
import launcher.contracts.agent
import launcher.contracts.phoneFor
import launcher.deeplink.DeepLinks
import launcher.downloads.Downloads
import launcher.drawing.fillBubble
import launcher.engine.PhoneMind
import launcher.engine.PhoneReader
import launcher.engine.SpeechDetector
import launcher.engine.WakeWord
import launcher.extractor.Extractor
import launcher.files.Files
import launcher.knowledge.Knowledge
import launcher.location.Location
import launcher.logbook.Logbook
import launcher.maildroid.Maildroid
import launcher.media.Media
import launcher.memory.Memory
import launcher.models.ModelStore
import launcher.notifications.Listener
import launcher.notifications.Notifications
import launcher.phonesettings.PhoneSettings
import launcher.phonesettings.Status
import launcher.phonetools.PhoneTools
import launcher.phrases.Phrases
import launcher.presence.Presence
import launcher.router.DataRouter
import launcher.scanner.AppScanner
import launcher.security.Security
import launcher.settings.SettingsHandler
import launcher.settings.Vault
import launcher.sims.Sims
import launcher.sound.SoundBox
import launcher.surroundings.Surroundings
import launcher.texts.Texts
import launcher.timers.Timers
import launcher.toolservers.ToolServers
import launcher.translator.Translator
import launcher.updates.Installer
import launcher.updates.Releases
import launcher.widgets.Widgets

/** Every module, each in its own [Slot]. This is the only place that knows how they are made and what each is handed. */
class Modules(context: Context, private val view: MutableStateFlow<View>, on: (Event) -> Unit) {
    /** What apps offer, as of the last scan. */
    @Volatile var shortcuts: List<Shortcut> = emptyList()

    /** The tools that other apps on this phone lend or have lent, as of the last time they were asked; null before that. */
    @Volatile var lent: List<AppTool>? = null

    /** What the launcher has a switch for, but MailDaemon now decides by itself. */
    val decidedElsewhere: Set<Access> get() = if (lent.orEmpty().any { it.asks && it.door == Maildroid.DOOR }) setOf(Access.MAILDROID, Access.MAIL_PICTURES) else emptySet()

    private val slots = mutableListOf<Slot<*>>()

    val logbook: Slot<Logbook> = slot("Debug log") { Logbook(context, { view.value.choices.verbose }) { view.value.choices.run { server?.let { listOf(it.apiKey, hostOf(it.address)) }.orEmpty() + toolServers.flatMap { listOf(it.key, it.host) } } } }
    val settings = slot("Settings") { SettingsHandler(context) }
    val connection = slot("Connection manager") { ConnectionManager { view.value.choices.server } }
    val library = slot("LocalAI") { Library(wire) }
    val router = slot("Data router") { DataRouter(ServerMind(wire, ::models), ::phoneMind) { view.value.choices.phoneFor(it) } }
    val phoneMind = slot("AI on the phone") { PhoneMind(context, ::note, ::modelFile) }
    val phoneReader: Slot<Reader> = slot("Search model on the phone") { PhoneReader(context, ::note) { modelFile(Use.SEARCH) } }
    val serverReader: Slot<Reader> = slot("Search model on the server") { ServerReader(wire) { view.value.choices.searchModel } }
    val store = slot("Models on the phone") { ModelStore(File(context.filesDir, "models")) }
    val downloads = slot("Download manager") { Downloads(File(context.filesDir, "downloads.json")) { change -> view.update { it.copy(offline = it.offline.copy(downloads = change(it.offline.downloads))) } } }
    val communication = slot("Conversation") { Communication(view) }
    val sound = slot("Sound") { SoundBox(context) }
    val engine = slot("Listening") { SpeechDetector(context.assets) }
    val wakeWord = slot("Wake word") { WakeWord(context.assets) }
    val presence = slot("Staying awake") { Presence(context) }
    val assistant = slot("Digital assistant") { Assistant(context) }
    val surroundings = slot("Surroundings") { Surroundings(context) }
    val scanner = slot("App scanner") { AppScanner(context) }
    val phoneTools = slot("Phone tools") { PhoneTools({ view.value.apps }, { shortcuts }, { view.value.choices.switches.filterValues { !it }.keys }) }
    val catalogue = slot("Actions") { Catalogue(::ownTools, { lent.orEmpty() }, ::outside) }
    val phrases = slot("Fixed phrases") { Phrases() }
    val briefing = slot("Instructions for the AI") { Briefing() }
    val security = slot("Security") { Security() }
    val translator = slot("Translator") { Translator() }
    val links = slot("App links") { DeepLinks(context) }
    val contacts = slot("Contacts") { Contacts(context) }
    val sims = slot("SIM cards") { Sims(context) }
    val chooser = slot("Chooser") { Chooser() }
    val files = slot("Files") { Files(context) }
    val extractor = slot("Reading of files and pages") { Extractor(context) }
    val clock = slot("Clock") { Clock(context) }
    val timers = slot("Timers") { Timers(context) }
    val location = slot("Location") { Location(context) }
    val media = slot("Music control") { Media(context, ComponentName(context, Listener::class.java)) }
    val appTools = slot("Tools of other apps") { AppTools(context, ::note) }
    val toolServers = slot("Tool servers") { ToolServers(File(context.filesDir, "toolservers"), serverWire, BuildConfig.VERSION_NAME) }
    val news = slot("News of other apps") { AppNews(context, appTools.use { it }) { note(it) } }
    val maildroid = slot("MailDaemon") { Maildroid { tool, arguments, looks -> appTools.use { it.use(Maildroid.DOOR, tool, arguments, looks) } } }
    val phoneStatus = slot("Phone status") { Status(context) }
    val calls = slot("Calls") { Calls(context) }
    val calendar = slot("Calendar") { PhoneCalendar(context) }
    val texts = slot("Texts") { Texts(context) }
    val notifications = slot("Notifications") { Notifications(context) }
    val phoneSettings = slot("Phone settings") { PhoneSettings(context) }
    val widgets = slot("Widgets") { Widgets(context) }
    val background = slot("Background") { Background(context) }
    val bubble = slot("Bubble") { Bubble(context, { left -> view.update { it.copy(bubbleLeft = left) } }) { window -> fillBubble(window, view, on) } }
    val releases = slot("Releases") { Releases(BuildConfig.VERSION_NAME, "https://api.github.com/repos/$REPOSITORY/releases/latest", "https://github.com/$REPOSITORY/releases/download/") { version -> "Alfodr-Launcher-$version-${BuildConfig.EDITION}.apk" } }
    val installer = slot("Installer") { Installer(context) }
    val chats = slot("Chats") { Chats(File(context.filesDir, "chats")) }
    val memory = slot("Memory") { Memory(File(context.filesDir, "memory"), File(context.filesDir, "memory.md"), Vault()::lock, Vault()::open) }
    val knowledge = slot("Knowledge") { Knowledge(File(context.filesDir, "knowledge/documents.db"), "libvec0.so") }

    val all: List<Slot<*>> get() = slots

    fun tryAgain(name: String) = slots.first { it.name == name }.tryAgain()

    private fun <M : Any> slot(name: String, make: () -> M) = Slot(name, ::showBroken, ::note, make).also(slots::add)

    /** "home.example" from "https://home.example:8080/ai". */
    private fun hostOf(address: String) = address.substringAfter("://").substringBefore('/').substringBefore(':')

    /** Notes [text] in the debug log. It can fail like any module, and then the launcher goes on without. */
    fun note(text: String, fault: Throwable? = null) { try { logbook.use { it.note(text, fault) } } catch (_: Problem) { } }

    /** As [note], for a small [step] that only a verbose log has. It must not hold the person's words. */
    fun detail(step: String) { try { logbook.use { it.detail(step) } } catch (_: Problem) { } }

    private fun showBroken() = view.update { now -> now.copy(broken = slots.filter { it.broken }.map { it.name }) }

    private fun modelFile(use: Use): File? = store.use { it.file(use) }

    /** The phone's own engines, for a [use] that they have a model for. */
    private fun phoneMind(use: Use): Mind? = if (modelFile(use) == null) null else phoneMind.use { it }

    /** Whether the phone may answer for [use] when the server can't. */
    fun phoneCan(use: Use) = view.value.choices.phoneFor(use) != PhoneUse.NEVER && modelFile(use) != null

    private fun models() = view.value.choices.let { Models(it.agent.model, it.hearModel, it.speakModel, it.voice) }

    /** The launcher's own phone tools. While they are off after a fault, the AI still has those of the other apps. */
    private fun ownTools(): List<PhoneTool> = try { phoneTools.use { it.all() } } catch (_: Problem) { emptyList() }

    /** The tools of the tool servers that are on. The AI can do without them. */
    private fun outside(): List<ServerTool> = try { view.value.choices.toolServers.filter(ToolServer::on).flatMap { server -> toolServers.use { it.known(server) } } } catch (_: Problem) { emptyList() }

    /** What goes to tool servers takes the same way out as everything else. */
    private val serverWire = object : ServerWire {
        override suspend fun <T> post(server: ToolServer, message: ByteArray, headers: Map<String, String>, read: (ServerReply) -> T): T = connection.use { it.post(server, message, headers, read) }
    }

    /** What backend communication sends goes through the connection manager, and no other way. */
    private val wire = object : Wire {
        override suspend fun <T> send(request: WebRequest, read: (InputStream) -> T): T {
            val what = "${request.method} ${request.path.substringBefore('?')}"
            val start = SystemClock.elapsedRealtime()
            detail("Asking the server: $what")
            return try {
                connection.use { it.send(request, read) }.also { detail("The server answered $what after ${SystemClock.elapsedRealtime() - start} ms") }
            } catch (failure: Throwable) {
                detail("No answer to $what after ${SystemClock.elapsedRealtime() - start} ms: ${failure.javaClass.simpleName} ${(failure as? Refused)?.code ?: ""}")
                throw failure
            }
        }
    }

    private companion object {
        /** Where new versions of the launcher come from. */
        const val REPOSITORY = "abnormisdictum/Alfodr-Launcher"
    }
}
