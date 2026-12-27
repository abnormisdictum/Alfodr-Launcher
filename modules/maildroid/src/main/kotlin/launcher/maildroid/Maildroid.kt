package launcher.maildroid

import launcher.contracts.AppAnswer
import launcher.contracts.Attachment
import launcher.contracts.Mail
import launcher.contracts.MailAccount
import launcher.contracts.MailFolder
import launcher.contracts.MailSearch
import launcher.contracts.NewMail
import launcher.contracts.WholeMail
import org.json.JSONArray
import org.json.JSONObject

/**
 * Reads and sends email through the MailDaemon app on this phone, as far as the person allowed it there. [use] has the app
 * do one of its tools, which may only look, and gives back what it says. Its calls can take minutes.
 */
class Maildroid(private val use: (tool: String, arguments: JSONObject, looks: Boolean) -> AppAnswer) {

    fun accounts(): List<MailAccount> = look("accounts").list("accounts").map { MailAccount(it.getString("id"), it.optString("name"), it.optString("address")) }

    fun folders(account: String): List<MailFolder> = look("folders", "account" to account).list("folders").map { MailFolder(it.getString("id"), it.optString("name")) }

    fun search(wanted: MailSearch): List<Mail> = look("search", "words" to wanted.words.ifEmpty { null }, "from" to wanted.from.ifEmpty { null }, "account" to wanted.account.ifEmpty { null }, "since" to wanted.since.ifEmpty { null }, "unreadOnly" to wanted.unread, "limit" to MOST).list("mails").map(::mail)

    fun read(mail: Mail): WholeMail = look("read", "id" to mail.id).let { found ->
        WholeMail(found.optString("text"), found.optString("replyAddress").ifEmpty { mail.fromAddress }, found.words("to"), found.list("files").map { it.optString("name") }, found.optBoolean("cut"), found.optBoolean("htmlOnly"))
    }

    /** How [mail] looks as a page, from top to bottom. MailDaemon draws it without reaching for anything on the internet. */
    fun pictures(mail: Mail): List<Attachment> = use("picture", arguments("id" to mail.id), true).files

    /** Sends [mail] and gives back what MailDaemon notes about it. */
    fun send(mail: NewMail): String = dataOf(change(
        "send", "account" to mail.account, "to" to JSONArray(mail.to), "cc" to JSONArray(mail.cc), "bcc" to JSONArray(mail.bcc),
        "subject" to mail.subject, "text" to mail.text, "replyTo" to mail.answers.ifEmpty { null },
    )).optString("note")

    fun move(mail: Mail, to: MailFolder) { change("move", "id" to mail.id, "folder" to to.id) }

    fun delete(mail: Mail, alsoOnServer: Boolean) { change("delete", "id" to mail.id, "alsoOnServer" to alsoOnServer) }

    private fun look(tool: String, vararg values: Pair<String, Any?>): JSONObject = dataOf(use(tool, arguments(*values), true))

    private fun change(tool: String, vararg values: Pair<String, Any?>): AppAnswer = use(tool, arguments(*values), false)

    private fun arguments(vararg values: Pair<String, Any?>) = JSONObject().apply { values.forEach { (name, value) -> if (value != null) put(name, value) } }

    private fun dataOf(answer: AppAnswer) = JSONObject(answer.data)

    companion object {
        const val DOOR = "io.github.abnormisdictum.maildaemon.launcher"
        private const val MOST = 15
    }
}

internal fun mail(one: JSONObject) = Mail(one.getString("id"), one.optString("account"), one.optString("from"), one.optString("fromAddress"), one.optString("subject"), one.optLong("at"), one.optBoolean("unread"), one.optBoolean("hasFiles"), one.optString("start"))

private fun JSONObject.list(name: String): List<JSONObject> = optJSONArray(name)?.let { all -> (0 until all.length()).map(all::getJSONObject) }.orEmpty()

private fun JSONObject.words(name: String): List<String> = optJSONArray(name)?.let { all -> (0 until all.length()).map(all::getString) }.orEmpty()
