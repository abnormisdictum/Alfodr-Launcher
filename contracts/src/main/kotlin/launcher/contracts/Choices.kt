package launcher.contracts

enum class Theme { FOLLOW_PHONE, LIGHT, DARK, BLACK, HIGH_CONTRAST, WALLPAPER }

/** When a model on the phone answers instead of the server's. */
enum class PhoneUse { NEVER, WHEN_AWAY, ALWAYS }

/** How the list of all apps looks. */
enum class DrawerStyle { LIST, NAMES, LETTERS, GRID, LARGE_GRID }

/** Everything the person chose in settings. [anyNetwork] allows downloads over mobile data. The server's key is kept apart and encrypted. */
data class Choices(
    val server: Server? = null,
    /** The servers with tools that the person added. */
    val toolServers: List<ToolServer> = emptyList(),
    /** Whom the person can talk to: always one at least. And who of them answers, and who does when the server is away. */
    val agents: List<Agent> = listOf(Agent("1")),
    val agentId: String = "1",
    val standInId: String = "",
    val hearModel: String = "",
    val speakModel: String = "",
    val voice: String = "",
    val speakReplies: Boolean = true,
    val tapOnly: Boolean = false,
    val theme: Theme = Theme.FOLLOW_PHONE,
    val pinned: List<String> = emptyList(),
    val setUp: Boolean = false,
    val projectId: String = "",
    /** Whether the server or the phone listens and speaks. Who thinks is up to the agent. */
    val phoneUse: Map<Use, PhoneUse> = mapOf(Use.HEAR to PhoneUse.NEVER, Use.SPEAK to PhoneUse.NEVER),
    val anyNetwork: Boolean = false,
    val drawer: DrawerStyle = DrawerStyle.LIST,
    val widgets: List<PlacedWidget> = emptyList(),
    val wake: Wake = Wake.NEVER,
    val wakeWords: String = "Hey Luna",
    val pause: Pause = Pause.NORMAL,
    /** Whether it listens again after a spoken answer, until nothing more is said. */
    val keepListening: Boolean = false,
    /** For how long conversations are put together in one chat on the server, from its first words on. */
    val chatMinutes: Int = 24 * 60,
    /** Whether the server also keeps what the launcher did by itself, without the AI. */
    val saveCommands: Boolean = false,
    /** Whether the agents remember anything, what happens when they learn something, and whether the server's memory is kept the same. */
    val keepsMemory: Boolean = true,
    val learns: Learns = Learns.TELL,
    val syncsMemory: Boolean = false,
    /** Whether documents are also found by their meaning, and whether a model on the server reads them for that instead of one on this phone. */
    val findsMeaning: Boolean = false,
    val serverReads: Boolean = false,
    val searchModel: String = "",
    /** The calendars that the launcher leaves out, by number. */
    val calendarsOff: Set<Long> = emptySet(),
    /** The calendar that new appointments go to; null until the person chose one. */
    val calendarToFill: Long? = null,
    /** What the person switched on or off for the launcher. What was never asked about isn't here. */
    val switches: Map<Access, Boolean> = emptyMap(),
    val asks: Asks = Asks.ONCE_PER_PART,
    /** The answers that the person gave once and for always. */
    val habits: List<Habit> = emptyList(),
    /** Whether the launcher does what fits its fixed phrases by itself, without the AI. */
    val fixedPhrases: Boolean = false,
    /** The phrases of the commands that the person changed something about, and the commands whose phrases are off. */
    val phrases: Map<Command, List<Phrase>> = emptyMap(),
    val commandsOff: Set<Command> = emptySet(),
    /** When it says aloud who calls. And whether it then listens for what to do about it, also on a locked phone. */
    val sayWho: SayWho = SayWho.HEADSET,
    val hearCalls: Boolean = true,
    val hearLocked: Boolean = false,
    /** Whether the automations run. */
    val runsAutomations: Boolean = true,
    /** Whether the debug log has every small step. */
    val verbose: Boolean = false,
    /** After how many minutes it looks on GitHub for a newer version of itself again; 0 is never. And when it does so next. */
    val lookEvery: Int = 0,
    val nextLook: Long = 0,
    /** The name of the picture behind the home screen; empty for none. */
    val background: String = "",
)
