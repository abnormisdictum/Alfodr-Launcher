package launcher.contracts

/** A part of a phrase that is different each time, by the [word] that stands for it and an [example]. */
enum class Blank(val word: String, val example: String) {
    PERSON("person", "Sam"),
    MESSAGE("message", "I'm late"),
    LANGUAGE("language", "Spanish"),
    SENDER("sender", "Anna"),
    LENGTH("length", "9 minutes"),
    NAME("name", "pasta"),
    TIMER("timer", "pasta"),
    TIME("time", "7:30"),
    DAY("day", "tomorrow"),
    NUMBER("number", "20"),
    SWITCH("on or off", "on"),
    APP("app", "Clock"),
    SETTING("setting", "bluetooth"),
    THEME("theme", "dark"),
    MUSIC("music", "something calm"),
    PLACE("place", "home"),
    WORDS("words", "good morning"),
}

/** The parts of the list of commands. */
enum class CommandGroup(val title: String) { PEOPLE("Calls and messages"), TIME("Time"), NOTIFICATIONS("Notifications"), PHONE("Phone"), MORE("More") }

/** What fixed phrases can be for. A command [needs] some blanks, and [takes] others if they are there. [asks] when it waits for the person's yes, which is decided elsewhere and only told here. */
enum class Command(val title: String, val group: CommandGroup, val needs: List<Blank> = emptyList(), val takes: List<Blank> = emptyList(), val asks: Boolean = false) {
    CALL("Call someone", CommandGroup.PEOPLE, listOf(Blank.PERSON), asks = true),
    TEXT("Send a text", CommandGroup.PEOPLE, listOf(Blank.PERSON, Blank.MESSAGE), listOf(Blank.LANGUAGE), asks = true),
    WHATSAPP("Write in WhatsApp", CommandGroup.PEOPLE, listOf(Blank.PERSON, Blank.MESSAGE), listOf(Blank.LANGUAGE), asks = true),
    REPLY("Reply to a message", CommandGroup.PEOPLE, listOf(Blank.PERSON, Blank.MESSAGE), listOf(Blank.LANGUAGE), asks = true),
    MISSED_CALLS("Missed calls", CommandGroup.PEOPLE),
    TIMER("Start a timer", CommandGroup.TIME, listOf(Blank.LENGTH), listOf(Blank.NAME)),
    STOP_TIMER("Stop a timer", CommandGroup.TIME, takes = listOf(Blank.TIMER)),
    SEE_TIMERS("What is set", CommandGroup.TIME),
    ALARM("Set an alarm", CommandGroup.TIME, listOf(Blank.TIME)),
    CALENDAR("Read the calendar", CommandGroup.TIME, takes = listOf(Blank.DAY)),
    READ_NOTIFICATIONS("Read notifications", CommandGroup.NOTIFICATIONS, takes = listOf(Blank.SENDER)),
    CLEAR_NOTIFICATIONS("Clear notifications", CommandGroup.NOTIFICATIONS, takes = listOf(Blank.SENDER)),
    VOLUME("Volume", CommandGroup.PHONE, listOf(Blank.NUMBER)),
    TORCH("Torch", CommandGroup.PHONE, listOf(Blank.SWITCH)),
    OPEN_APP("Open an app", CommandGroup.PHONE, listOf(Blank.APP)),
    SETTINGS("Open a settings page", CommandGroup.PHONE, listOf(Blank.SETTING)),
    THEME("Change the theme", CommandGroup.PHONE, listOf(Blank.THEME)),
    PLAY("Play music", CommandGroup.MORE, listOf(Blank.MUSIC), listOf(Blank.APP)),
    NAVIGATE("Show the way", CommandGroup.MORE, listOf(Blank.PLACE)),
    TRANSLATE("Translate", CommandGroup.MORE, listOf(Blank.WORDS, Blank.LANGUAGE)),
    END("End the conversation", CommandGroup.MORE),
}

/** What someone can say for [command]: [words] with blanks in brackets, as in "call [person]". [fixed] is what goes into blanks that the words don't have. */
data class Phrase(val command: Command, val words: String, val fixed: Map<Blank, String> = emptyMap())

/** What a phrase that was said comes to: the [command], and what its blanks held. */
data class Meant(val command: Command, val values: Map<Blank, String>)

/** The pages about phrases: all [phrases] there are now, the [command] and the phrase that are open, what the words that are [tried] would do, and what is [wrong] with the phrase being written. */
data class PhraseDesk(val phrases: List<Phrase> = emptyList(), val command: Command? = null, val open: Phrase? = null, val tried: String = "", val wrong: String = "")
