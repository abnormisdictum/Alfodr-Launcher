package launcher.contracts

/** What the launcher may use, one switch for each ability: its [label], and [why] it is needed. */
enum class Access(val label: String, val why: String) {
    MICROPHONE("Microphone", "Hear you, only while you talk to it or while it waits for the wake word"),
    NOTIFY("Show notifications", "Run timers and ring when they end, show how downloads go, and that it listens for the wake word in every app"),
    HOME_NETWORK("Home network", "Reach a server at home, on Android 17 or newer"),
    CONTACTS("Read contacts", "Find people, so that “call Dad” works. It never changes them"),
    CALENDAR("Read calendar", "Tell you what is on"),
    CHANGE_CALENDAR("Change calendar", "Add, change and delete events, after your yes"),
    PHONE("Place calls", "Call someone, after your yes"),
    ANSWER_CALLS("Answer and end calls", "Pick up or hang up when you say so"),
    MISSED_CALLS("See recent calls", "Tell you who called, and when"),
    SIM_CARDS("Tell SIM cards apart", "Call and text from the right one, if you have two. Android also lets it see whether you are in a call"),
    SEND_TEXTS("Send texts", "Send a text message (SMS), after your yes"),
    READ_TEXTS("Read texts", "Tell you what people wrote by SMS"),
    NOTIFICATIONS("Read notifications", "Tell you what waits, reply after your yes, and see what music plays"),
    MAILDROID("Email in MailDaemon", "Search, read and sort your mail, and send it after your yes. MailDaemon has a switch for each of these too"),
    MAIL_PICTURES("Pictures of emails", "Give the AI on your server pictures of an email that has no plain text. It needs a model that can see pictures. MailDaemon has a switch for this too"),
    LOCATION("Location", "Tell where you are, only when you ask and after your yes"),
    QUIET_MODE("Do not disturb", "Turn its own quiet mode on and off, and silence the phone"),
    BRIGHTNESS("Screen settings", "Change the brightness, rotation and how long the screen stays on"),
    BUBBLE("Bubble over other apps", "Stay with you when you open an app by voice"),
}

/** How often the person is asked before an AI on the server gets something private: each time, once in a chat for each part of the phone, or once in a chat for all. */
enum class Asks { EVERY_TIME, ONCE_PER_PART, ONCE_PER_CHAT }
