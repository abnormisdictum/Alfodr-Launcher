package launcher.settings

import android.content.Context
import android.content.SharedPreferences
import launcher.contracts.Access
import launcher.contracts.Agent
import launcher.contracts.Asks
import launcher.contracts.Blank
import launcher.contracts.Choices
import launcher.contracts.Command
import launcher.contracts.DrawerStyle
import launcher.contracts.Habit
import launcher.contracts.Learns
import launcher.contracts.Pause
import launcher.contracts.PhoneUse
import launcher.contracts.Phrase
import launcher.contracts.PlacedWidget
import launcher.contracts.SayWho
import launcher.contracts.Server
import launcher.contracts.ServerAsks
import launcher.contracts.Theme
import launcher.contracts.ToolServer
import launcher.contracts.Use
import launcher.contracts.Wake
import org.json.JSONArray
import org.json.JSONObject

/** Keeps the person's choices on the phone, with the servers' keys encrypted by [lock] and read again by [open]. */
class SettingsHandler constructor(private val store: SharedPreferences, private val lock: (String) -> String, private val open: (String) -> String) {

    constructor(context: Context) : this(context.getSharedPreferences("choices", Context.MODE_PRIVATE), Vault()::lock, Vault()::open)

    init {
        if (store.contains("agentOpening")) leaveAgent()
        if (!store.contains("agents") && store.contains("wishes")) makeAgents()
    }

    fun read(): Choices = Choices(
        server = server(),
        toolServers = toolServers(),
        agents = agents(),
        agentId = text("agentId").ifEmpty { Choices().agentId },
        standInId = text("standInId"),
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
        phoneUse = listOf(Use.HEAR, Use.SPEAK).associateWith(::phoneUse),
        anyNetwork = store.getBoolean("anyNetwork", false),
        drawer = DrawerStyle.entries.find { it.name == text("drawer") } ?: DrawerStyle.LIST,
        widgets = text("widgets").lines().mapNotNull(::widget),
        wake = Wake.entries.find { it.name == text("wake") } ?: Wake.NEVER,
        wakeWords = text("wakeWords").ifEmpty { Choices().wakeWords },
        pause = Pause.entries.find { it.name == text("pause") } ?: Pause.NORMAL,
        keepListening = store.getBoolean("keepListening", false),
        chatMinutes = store.getInt("chatMinutes", Choices().chatMinutes),
        saveCommands = store.getBoolean("saveCommands", false),
        keepsMemory = store.getBoolean("keepsMemory", true),
        learns = Learns.entries.find { it.name == text("learns") } ?: Choices().learns,
        syncsMemory = store.getBoolean("syncsMemory", false),
        findsMeaning = store.getBoolean("findsMeaning", false),
        serverReads = store.getBoolean("serverReads", false),
        searchModel = text("searchModel"),
        calendarsOff = text("calendarsOff").split(' ').mapNotNull(String::toLongOrNull).toSet(),
        calendarToFill = text("calendarToFill").toLongOrNull(),
        switches = Access.entries.filter { store.contains("may.$it") }.associateWith { store.getBoolean("may.$it", false) },
        asks = Asks.entries.find { it.name == text("asks") } ?: Choices().asks,
        habits = habits(),
        fixedPhrases = store.getBoolean("fixedPhrases", false),
        phrases = phrases(),
        commandsOff = text("commandsOff").split(' ').mapNotNull { name -> Command.entries.find { it.name == name } }.toSet(),
        sayWho = SayWho.entries.find { it.name == text("sayWho") } ?: Choices().sayWho,
        hearCalls = store.getBoolean("hearCalls", true),
        hearLocked = store.getBoolean("hearLocked", false),
        runsAutomations = store.getBoolean("runsAutomations", true),
        verbose = store.getBoolean("verbose", false),
        lookEvery = store.getInt("lookEvery", 0),
        nextLook = store.getLong("nextLook", 0),
    )

    fun write(choices: Choices) = store.edit().run {
        putString("address", choices.server?.address.orEmpty())
        putString("key", locked(choices.server?.apiKey.orEmpty()))
        putBoolean("plainAllowed", choices.server?.plainAllowed == true)
        putString("toolServers", JSONArray(choices.toolServers.map(::json)).toString())
        putString("agents", JSONArray(choices.agents.map(::json)).toString())
        putString("agentId", choices.agentId)
        putString("standInId", choices.standInId)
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
        putString("widgets", choices.widgets.joinToString("\n") { "${it.id} ${it.tall} ${it.name.replace('\n', ' ')}" })
        putString("wake", choices.wake.name)
        putString("wakeWords", choices.wakeWords)
        putString("pause", choices.pause.name)
        putBoolean("keepListening", choices.keepListening)
        putInt("chatMinutes", choices.chatMinutes)
        putBoolean("saveCommands", choices.saveCommands)
        putBoolean("keepsMemory", choices.keepsMemory)
        putString("learns", choices.learns.name)
        putBoolean("syncsMemory", choices.syncsMemory)
        putBoolean("findsMeaning", choices.findsMeaning)
        putBoolean("serverReads", choices.serverReads)
        putString("searchModel", choices.searchModel)
        putString("calendarsOff", choices.calendarsOff.joinToString(" "))
        putString("calendarToFill", choices.calendarToFill?.toString())
        choices.switches.forEach { (access, on) -> putBoolean("may.$access", on) }
        putString("asks", choices.asks.name)
        putString("habits", JSONArray(choices.habits.map { JSONArray(listOf(it.key, it.about, it.id, it.label)) }).toString())
        putBoolean("fixedPhrases", choices.fixedPhrases)
        putString("phrases", written(choices.phrases))
        putString("commandsOff", choices.commandsOff.joinToString(" ") { it.name })
        putString("sayWho", choices.sayWho.name)
        putBoolean("hearCalls", choices.hearCalls)
        putBoolean("hearLocked", choices.hearLocked)
        putBoolean("runsAutomations", choices.runsAutomations)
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

    /** Until version 0.2.19 there was one assistant. It becomes the first agent and, if the phone stepped in for it, a second one does that from now on. */
    private fun makeAgents() = store.edit().run {
        val first = Agent("1", behaviour = text("wishes"), model = text("chatModel"), onPhone = phoneUse(Use.CHAT) == PhoneUse.ALWAYS, showThinking = store.getBoolean("showThinking", false))
        val second = if (phoneUse(Use.CHAT) == PhoneUse.WHEN_AWAY) first.copy(id = "2", name = "On this phone", onPhone = true) else null
        putString("agents", JSONArray(listOfNotNull(first, second).map(::json)).toString())
        putString("standInId", second?.id.orEmpty())
        listOf("wishes", "chatModel", "showThinking", "phoneUse.${Use.CHAT}").forEach(::remove)
        apply()
    }

    private fun json(agent: Agent) = JSONObject().put("id", agent.id).put("name", agent.name).put("behaviour", agent.behaviour).put("model", agent.model).put("onPhone", agent.onPhone).put("showThinking", agent.showThinking).put("off", JSONArray(agent.off)).put("outside", JSONArray(agent.outside))

    private fun agents(): List<Agent> = JSONArray(text("agents").ifEmpty { "[]" }).let { all -> (0 until all.length()).map(all::getJSONObject).map(::agent) }.ifEmpty { Choices().agents }

    private fun agent(json: JSONObject) = Agent(json.getString("id"), json.getString("name"), json.getString("behaviour"), json.getString("model"), json.getBoolean("onPhone"), json.getBoolean("showThinking"), names(json.getJSONArray("off")), names(json.optJSONArray("outside")))

    private fun names(all: JSONArray?): Set<String> = if (all == null) emptySet() else (0 until all.length()).map(all::getString).toSet()

    private fun json(server: ToolServer) = JSONObject().put("id", server.id).put("name", server.name).put("address", server.address).put("key", locked(server.key)).put("plainAllowed", server.plainAllowed).put("on", server.on).put("asks", server.asks.name)

    private fun toolServers(): List<ToolServer> = JSONArray(text("toolServers").ifEmpty { "[]" }).let { all -> (0 until all.length()).map(all::getJSONObject) }.map { json ->
        ToolServer(json.getString("id"), json.getString("name"), json.getString("address"), opened(json.getString("key")), json.getBoolean("plainAllowed"), json.getBoolean("on"), ServerAsks.entries.find { it.name == json.getString("asks") } ?: ServerAsks.ALWAYS)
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

    private fun server(): Server? = text("address").ifEmpty { null }?.let { Server(it, opened(text("key")), store.getBoolean("plainAllowed", false)) }

    /** A key that can't be read any more, as after a reset of the phone's key storage, has to be entered again. */
    private fun opened(key: String): String = runCatching { if (key.isEmpty()) "" else open(key) }.getOrDefault("")

    private fun locked(key: String) = if (key.isEmpty()) "" else lock(key)

    private fun text(name: String) = store.getString(name, null).orEmpty()
}
