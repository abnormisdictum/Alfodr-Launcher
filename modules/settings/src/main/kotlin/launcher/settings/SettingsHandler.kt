package launcher.settings

import android.content.Context
import android.content.SharedPreferences
import launcher.contracts.Access
import launcher.contracts.Asks
import launcher.contracts.Blank
import launcher.contracts.Choices
import launcher.contracts.Command
import launcher.contracts.DrawerStyle
import launcher.contracts.Habit
import launcher.contracts.Pause
import launcher.contracts.PhoneUse
import launcher.contracts.Phrase
import launcher.contracts.PlacedWidget
import launcher.contracts.SayWho
import launcher.contracts.Server
import launcher.contracts.Theme
import launcher.contracts.Use
import launcher.contracts.Wake
import org.json.JSONArray
import org.json.JSONObject

/** Keeps the person's choices on the phone, with the server's key encrypted by [lock] and read again by [open]. */
class SettingsHandler internal constructor(private val store: SharedPreferences, private val lock: (String) -> String, private val open: (String) -> String) {

    constructor(context: Context) : this(context.getSharedPreferences("choices", Context.MODE_PRIVATE), Vault()::lock, Vault()::open)

    init { if (store.contains("agentOpening")) leaveAgent() }

    fun read(): Choices = Choices(
        server = server(),
        chatModel = text("chatModel"),
        hearModel = text("hearModel"),
        speakModel = text("speakModel"),
        voice = text("voice"),
        speakReplies = store.getBoolean("speakReplies", true),
        tapOnly = store.getBoolean("tapOnly", false),
        theme = Theme.entries.find { it.name == text("theme") } ?: Theme.FOLLOW_PHONE,
        background = text("background"),
        pinned = text("pinned").split(' ').filter(String::isNotEmpty),
        setUp = store.getBoolean("setUp", false),
        projectId = text("projectId"),
        phoneUse = Use.entries.associateWith(::phoneUse),
        anyNetwork = store.getBoolean("anyNetwork", false),
        drawer = DrawerStyle.entries.find { it.name == text("drawer") } ?: DrawerStyle.LIST,
        wishes = text("wishes"),
        widgets = text("widgets").lines().mapNotNull(::widget),
        wake = Wake.entries.find { it.name == text("wake") } ?: Wake.NEVER,
        wakeWords = text("wakeWords").ifEmpty { Choices().wakeWords },
        pause = Pause.entries.find { it.name == text("pause") } ?: Pause.NORMAL,
        keepListening = store.getBoolean("keepListening", false),
        chatMinutes = store.getInt("chatMinutes", Choices().chatMinutes),
        saveCommands = store.getBoolean("saveCommands", false),
        calendarsOff = text("calendarsOff").split(' ').mapNotNull(String::toLongOrNull).toSet(),
        calendarToFill = text("calendarToFill").toLongOrNull(),
        switches = Access.entries.filter { store.contains("may.$it") }.associateWith { store.getBoolean("may.$it", false) },
        asks = Asks.entries.find { it.name == text("asks") } ?: Choices().asks,
        habits = habits(),
        showThinking = store.getBoolean("showThinking", false),
        fixedPhrases = store.getBoolean("fixedPhrases", false),
        phrases = phrases(),
        commandsOff = text("commandsOff").split(' ').mapNotNull { name -> Command.entries.find { it.name == name } }.toSet(),
        sayWho = SayWho.entries.find { it.name == text("sayWho") } ?: Choices().sayWho,
        hearCalls = store.getBoolean("hearCalls", true),
        hearLocked = store.getBoolean("hearLocked", false),
        verbose = store.getBoolean("verbose", false),
        lookEvery = store.getInt("lookEvery", 0),
        nextLook = store.getLong("nextLook", 0),
    )

    fun write(choices: Choices) = store.edit().run {
        putString("address", choices.server?.address.orEmpty())
        putString("key", choices.server?.apiKey.orEmpty().let { if (it.isEmpty()) "" else lock(it) })
        putBoolean("plainAllowed", choices.server?.plainAllowed == true)
        putString("chatModel", choices.chatModel)
        putString("hearModel", choices.hearModel)
        putString("speakModel", choices.speakModel)
        putString("voice", choices.voice)
        putBoolean("speakReplies", choices.speakReplies)
        putBoolean("tapOnly", choices.tapOnly)
        putString("theme", choices.theme.name)
        putString("background", choices.background)
        putString("pinned", choices.pinned.joinToString(" "))
        putBoolean("setUp", choices.setUp)
        putString("projectId", choices.projectId)
        choices.phoneUse.forEach { (use, phoneUse) -> putString("phoneUse.$use", phoneUse.name) }
        putBoolean("anyNetwork", choices.anyNetwork)
        putString("drawer", choices.drawer.name)
        putString("wishes", choices.wishes)
        putString("widgets", choices.widgets.joinToString("\n") { "${it.id} ${it.tall} ${it.name.replace('\n', ' ')}" })
        putString("wake", choices.wake.name)
        putString("wakeWords", choices.wakeWords)
        putString("pause", choices.pause.name)
        putBoolean("keepListening", choices.keepListening)
        putInt("chatMinutes", choices.chatMinutes)
        putBoolean("saveCommands", choices.saveCommands)
        putString("calendarsOff", choices.calendarsOff.joinToString(" "))
        putString("calendarToFill", choices.calendarToFill?.toString())
        choices.switches.forEach { (access, on) -> putBoolean("may.$access", on) }
        putString("asks", choices.asks.name)
        putString("habits", JSONArray(choices.habits.map { JSONArray(listOf(it.key, it.about, it.id, it.label)) }).toString())
        putBoolean("showThinking", choices.showThinking)
        putBoolean("fixedPhrases", choices.fixedPhrases)
        putString("phrases", written(choices.phrases))
        putString("commandsOff", choices.commandsOff.joinToString(" ") { it.name })
        putString("sayWho", choices.sayWho.name)
        putBoolean("hearCalls", choices.hearCalls)
        putBoolean("hearLocked", choices.hearLocked)
        putBoolean("verbose", choices.verbose)
        putInt("lookEvery", choices.lookEvery)
        putLong("nextLook", choices.nextLook)
        apply()
    }

    /** Until version 0.2.17, an agent on the server could be the assistant. What the person wrote for it goes to their wishes. While it was chosen, the phone's model only stepped in for it, and that stays so. */
    private fun leaveAgent() = store.edit().run {
        putString("wishes", listOf(text("agentOpening"), text("wishes")).filter(String::isNotEmpty).joinToString("\n"))
        if (text("agent").isNotEmpty() && phoneUse(Use.CHAT) == PhoneUse.ALWAYS) putString("phoneUse.${Use.CHAT}", PhoneUse.WHEN_AWAY.name)
        listOf("agent", "agentName", "agentProject", "agentOpening", "agentTalk", "agentChatAt").forEach(::remove)
        apply()
    }

    /** Earlier versions had one choice for all uses: it counts for each until that has its own. */
    private fun phoneUse(use: Use) = text("phoneUse.$use").ifEmpty { text("phoneUse") }.let { name -> PhoneUse.entries.find { it.name == name } } ?: PhoneUse.NEVER

    /** A widget from its line: number, height and name. */
    private fun widget(line: String): PlacedWidget? = line.split(' ', limit = 3).takeIf { it.size == 3 }?.let { (id, tall, name) -> PlacedWidget(id.toInt(), name, tall.toInt()) }

    private fun habits(): List<Habit> = JSONArray(text("habits").ifEmpty { "[]" }).let { all -> (0 until all.length()).map(all::getJSONArray).map { Habit(it.getString(0), it.getString(1), it.getString(2), it.getString(3)) } }

    private fun written(phrases: Map<Command, List<Phrase>>): String = JSONObject(phrases.entries.associate { (command, all) -> command.name to JSONArray(all.map { JSONArray(listOf(it.words, JSONObject(it.fixed.mapKeys { (blank, _) -> blank.name }))) }) }).toString()

    /** Commands and blanks that this version doesn't know are left out. */
    private fun phrases(): Map<Command, List<Phrase>> = JSONObject(text("phrases").ifEmpty { "{}" }).let { all -> Command.entries.filter { all.has(it.name) }.associateWith { phrases(it, all.getJSONArray(it.name)) } }

    private fun phrases(command: Command, all: JSONArray): List<Phrase> = (0 until all.length()).map(all::getJSONArray).map { one ->
        val fixed = one.getJSONObject(1)
        Phrase(command, one.getString(0), Blank.entries.filter { fixed.has(it.name) }.associateWith { fixed.getString(it.name) })
    }

    private fun server(): Server? = text("address").ifEmpty { null }?.let { Server(it, key(), store.getBoolean("plainAllowed", false)) }

    /** A key that can't be read any more, as after a reset of the phone's key storage, has to be entered again. */
    private fun key(): String = runCatching { text("key").let { if (it.isEmpty()) "" else open(it) } }.getOrDefault("")

    private fun text(name: String) = store.getString(name, null).orEmpty()
}
