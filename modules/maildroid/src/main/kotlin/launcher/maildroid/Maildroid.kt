package launcher.maildroid

import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.ParcelFileDescriptor
import java.util.UUID
import launcher.contracts.Attachment
import launcher.contracts.Mail
import launcher.contracts.MailAccount
import launcher.contracts.MailFolder
import launcher.contracts.MailSearch
import launcher.contracts.NewMail
import launcher.contracts.Problem
import launcher.contracts.WholeMail
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Reads and sends email through the MailDaemon app on this phone, as far as the person allowed it there. Its calls can take minutes. */
class Maildroid(private val context: Context) {

    fun accounts(): List<MailAccount> = ask("accounts").list("accounts").map { MailAccount(it.getString("id"), it.optString("name"), it.optString("address")) }

    fun folders(account: String): List<MailFolder> = ask("folders", "account" to account).list("folders").map { MailFolder(it.getString("id"), it.optString("name")) }

    fun search(wanted: MailSearch): List<Mail> = ask("search", "words" to wanted.words, "from" to wanted.from, "account" to wanted.account, "since" to wanted.since, "unreadOnly" to wanted.unread, "limit" to MOST).list("mails").map(::mail)

    fun read(mail: Mail): WholeMail = ask("read", "id" to mail.id).let { found ->
        WholeMail(found.optString("text"), found.optString("replyAddress").ifEmpty { mail.fromAddress }, found.words("to"), found.list("files").map { it.optString("name") }, found.optBoolean("cut"), found.optBoolean("htmlOnly"))
    }

    /** How [mail] looks as a page, from top to bottom. MailDaemon draws it without reaching for anything on the internet. */
    @Suppress("DEPRECATION") // The new way is for Android 13 and later, and does the same.
    fun pictures(mail: Mail): List<Attachment> {
        val files = call("picture", "id" to mail.id)?.also(::answerIn)?.getParcelableArrayList<ParcelFileDescriptor>("pictures").orEmpty()
        return files.mapIndexed { index, file -> Attachment("mail-${index + 1}.jpg", "image/jpeg", ParcelFileDescriptor.AutoCloseInputStream(file).use { it.readBytes() }) }
    }

    /** Sends [mail] and gives back what MailDaemon notes about it. It is never sent again by itself: nobody could tell whether the first one went out. */
    fun send(mail: NewMail): String = ask(
        "send", "account" to mail.account, "to" to JSONArray(mail.to), "cc" to JSONArray(mail.cc), "bcc" to JSONArray(mail.bcc),
        "subject" to mail.subject, "text" to mail.text, "replyTo" to mail.answers, "requestId" to UUID.randomUUID().toString(),
    ).optString("note")

    fun move(mail: Mail, to: MailFolder) { ask("move", "id" to mail.id, "folder" to to.id) }

    fun delete(mail: Mail, alsoOnServer: Boolean) { ask("delete", "id" to mail.id, "alsoOnServer" to alsoOnServer) }

    // Without an answer MailDaemon may have been stopped in the middle of it.
    private fun ask(method: String, vararg values: Pair<String, Any>): JSONObject = answerIn(call(method, *values) ?: throw Problem(problemFor(if (method == "send") "unsure" else "failed")))

    private fun call(method: String, vararg values: Pair<String, Any>): Bundle? {
        check()
        val request = JSONObject().apply { values.filter { it.second != "" }.forEach { (name, value) -> put(name, value) } }
        return try {
            context.contentResolver.call(AUTHORITY, method, null, Bundle().apply { putString("request", request.toString()) })
        } catch (refused: SecurityException) {
            throw Problem("MailDaemon didn't let this launcher in.", cause = refused)
        } catch (gone: IllegalArgumentException) {
            throw Problem(problemFor("off"), cause = gone)
        }
    }

    /** What MailDaemon says in [answer], unless that is what went wrong. */
    private fun answerIn(answer: Bundle): JSONObject {
        val said = try { JSONObject(answer.getString("answer").orEmpty()) } catch (broken: JSONException) { throw Problem(problemFor("failed"), cause = broken) }
        val error = said.optString("error")
        if (error.isNotEmpty()) throw Problem(problemFor(error))
        return said
    }

    /** Another app could take the name of the real one, but not its signature. */
    private fun check() {
        val app = context.packageManager.resolveContentProvider(AUTHORITY, 0)?.packageName ?: throw Problem(problemFor("off"))
        if (!context.packageManager.hasSigningCertificate(app, SIGNATURE.chunked(2).map { it.toInt(16).toByte() }.toByteArray(), PackageManager.CERT_INPUT_SHA256)) throw Problem("The MailDaemon on this phone isn't the real one, so the launcher doesn't use it.")
    }

    companion object {
        const val AUTHORITY = "io.github.abnormisdictum.maildaemon.launcher"
        private const val SIGNATURE = "aff9f629f19d9c9822a4b7e32c0807a56ca61b7ddc33a1d8680a1f08db3720dd"
        private const val MOST = 15
    }
}

internal fun mail(one: JSONObject) = Mail(one.getString("id"), one.optString("account"), one.optString("from"), one.optString("fromAddress"), one.optString("subject"), one.optLong("at"), one.optBoolean("unread"), one.optBoolean("hasFiles"), one.optString("start"))

/** What the person is told when MailDaemon gives this [error]. */
internal fun problemFor(error: String): String = when (error) {
    "off" -> "That isn't switched on in MailDaemon. Look for the launcher in MailDaemon's settings."
    "locked" -> "Unlock your phone first."
    "signed_out" -> "MailDaemon isn't signed in to your mail server."
    "not_found" -> "MailDaemon doesn't find that any more. Look it up again."
    "offline" -> "MailDaemon can't reach your mail server now."
    "unsure" -> "Nobody can tell whether the mail went out. Look in your sent mail before you try again."
    else -> "MailDaemon couldn't do that."
}

private fun JSONObject.list(name: String): List<JSONObject> = optJSONArray(name)?.let { all -> (0 until all.length()).map(all::getJSONObject) }.orEmpty()

private fun JSONObject.words(name: String): List<String> = optJSONArray(name)?.let { all -> (0 until all.length()).map(all::getString) }.orEmpty()
