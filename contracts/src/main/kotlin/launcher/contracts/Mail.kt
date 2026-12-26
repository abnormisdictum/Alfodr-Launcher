package launcher.contracts

/** An account of the mail app. [id] is the app's own name for it. */
data class MailAccount(val id: String, val name: String, val address: String)

data class MailFolder(val id: String, val name: String)

/** An email in a list, with how it starts. [account] is the id of the account it came to. */
data class Mail(val id: String, val account: String, val from: String, val fromAddress: String, val subject: String, val at: Long, val unread: Boolean = false, val hasFiles: Boolean = false, val start: String = "")

/** An email with all its [text]. A reply goes to [replyTo]. One that [isPage] came as a web page only: its text is what could be made of that. */
data class WholeMail(val text: String, val replyTo: String, val to: List<String>, val files: List<String>, val cut: Boolean = false, val isPage: Boolean = false)

/** Which emails to look for. What is empty doesn't count. */
data class MailSearch(val words: String = "", val from: String = "", val account: String = "", val unread: Boolean = false, val since: String = "")

/** An email to send. [answers] is the id of the one that it replies to, if any. */
data class NewMail(val account: String, val to: List<String>, val cc: List<String>, val bcc: List<String>, val subject: String, val text: String, val answers: String = "")
