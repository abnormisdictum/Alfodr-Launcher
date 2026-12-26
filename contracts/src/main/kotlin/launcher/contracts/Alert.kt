package launcher.contracts

/** A notification that waits on the phone. With an empty [key], it is still to be found by [from], a person or an app. [mail] when it tells of an email. [buttons] are the ones that may be pressed for the person. */
data class Alert(val from: String, val key: String = "", val app: String = "", val text: String = "", val at: Long = 0, val canReply: Boolean = false, val mail: Boolean = false, val buttons: List<String> = emptyList())
