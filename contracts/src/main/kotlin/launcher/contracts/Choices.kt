package launcher.contracts

enum class Theme { FOLLOW_PHONE, LIGHT, DARK, BLACK, HIGH_CONTRAST, WALLPAPER }

/** When a model on the phone answers instead of the server's. */
enum class PhoneUse { NEVER, WHEN_AWAY, ALWAYS }

/** How the list of all apps looks. */
enum class DrawerStyle { LIST, NAMES, LETTERS, GRID, LARGE_GRID }

/** Everything the person chose in settings. [anyNetwork] allows downloads over mobile data. The server's key is kept apart and encrypted. */
data class Choices(
    val server: Server? = null,
    val chatModel: String = "",
    val hearModel: String = "",
    val speakModel: String = "",
    val voice: String = "",
    val speakReplies: Boolean = true,
    val tapOnly: Boolean = false,
    val theme: Theme = Theme.FOLLOW_PHONE,
    val pinned: List<String> = emptyList(),
    val setUp: Boolean = false,
    val projectId: String = "",
    /** Whether the server or the phone does it, for each use on its own. */
    val phoneUse: Map<Use, PhoneUse> = Use.entries.associateWith { PhoneUse.NEVER },
    val anyNetwork: Boolean = false,
    val drawer: DrawerStyle = DrawerStyle.LIST,
    /** How the AI should talk and behave, in the person's own words. */
    val wishes: String = "",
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
    /** The calendars that the launcher leaves out, by number. */
    val calendarsOff: Set<Long> = emptySet(),
    /** The calendar that new appointments go to; null until the person chose one. */
    val calendarToFill: Long? = null,
    /** The agent on the server that is the assistant; none when a model is. */
    val agent: Agent? = null,
    /** How the first words of a chat to it begin; empty for the launcher's own. */
    val agentOpening: String = "",
    /** The chat with that agent, and when it began. */
    val agentChat: String = "",
    val agentChatAt: Long = 0,
    /** What the person switched on or off for the launcher. What was never asked about isn't here. */
    val switches: Map<Access, Boolean> = emptyMap(),
    val asks: Asks = Asks.ONCE_PER_PART,
    /** The answers that the person gave once and for always. */
    val habits: List<Habit> = emptyList(),
    /** Whether answers have a bulb that shows how the AI got there. */
    val showThinking: Boolean = false,
    /** Whether the launcher does what fits its fixed phrases by itself, without the AI. */
    val fixedPhrases: Boolean = false,
    /** The phrases of the commands that the person changed something about, and the commands whose phrases are off. */
    val phrases: Map<Command, List<Phrase>> = emptyMap(),
    val commandsOff: Set<Command> = emptySet(),
    /** When it says aloud who calls. And whether it then listens for what to do about it, also on a locked phone. */
    val sayWho: SayWho = SayWho.HEADSET,
    val hearCalls: Boolean = true,
    val hearLocked: Boolean = false,
    /** Whether the debug log has every small step. */
    val verbose: Boolean = false,
    /** After how many minutes it looks on GitHub for a newer version of itself again; 0 is never. And when it does so next. */
    val lookEvery: Int = 0,
    val nextLook: Long = 0,
    /** The name of the picture behind the home screen; empty for none. */
    val background: String = "",
)
