package launcher.contracts

/** One part of the phone, with tools of its own. An AI sees only the names at first, with what they are [about] where that isn't clear, and asks for the tools of one. */
enum class Domain(val about: String = "") {
    CALLS("also who called"),
    MESSAGES("send SMS and chat messages, read SMS"),
    EMAIL,
    CONTACTS,
    CALENDAR,
    CLOCK("alarms, timers, reminders"),
    NOTIFICATIONS("what came in, also from chat apps"),
    APPS,
    MEDIA("music"),
    PLACES("maps, the way"),
    FILES("photos, camera, clipboard"),
    DEVICE("settings, battery, torch, volume"),
}
