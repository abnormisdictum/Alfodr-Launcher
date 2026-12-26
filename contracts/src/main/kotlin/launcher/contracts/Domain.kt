package launcher.contracts

/** One part of the phone, with tools of its own. An AI sees only the parts at first, and asks for the tools of one. */
enum class Domain(val about: String) {
    PHONE("calls"),
    MESSAGES("text messages and messenger apps"),
    EMAIL("emails and mail apps"),
    CONTACTS("people in the contacts"),
    CALENDAR("the calendar"),
    CLOCK("alarms, timers and reminders"),
    NOTIFICATIONS("notifications of all apps"),
    APPS("the installed apps"),
    MEDIA("music and media"),
    PLACES("maps and places"),
    FILES("picking files and photos, the camera and the clipboard"),
    DEVICE("phone settings"),
}
