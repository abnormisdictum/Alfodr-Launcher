package launcher.apptools

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.ParcelFileDescriptor
import java.util.UUID
import launcher.contracts.App
import launcher.contracts.AppAnswer
import launcher.contracts.AppTool
import launcher.contracts.Attachment
import launcher.contracts.Problem
import org.json.JSONException
import org.json.JSONObject

/**
 * Uses the tools of other apps on this phone. The messages have the format of MCP, but go only from app to app, through
 * Android's own call: nothing outside the phone can reach them. Calls can take minutes.
 */
class AppTools(private val context: Context, private val note: (String, Throwable) -> Unit) {
    private val packages = context.packageManager

    /** The theme that each door took last. */
    private val themes = mutableMapOf<String, String>()

    /** What the apps lend now that are signed with the launcher's own key. One that fails doesn't hide the others. An app that takes a theme gets the present [theme], if it hasn't yet. */
    fun all(theme: String): List<AppTool> = doors().flatMap { door ->
        try {
            val tools = toolsOf(door)
            if (takesTheme(tools) && themes[door] != theme) giveTheme(door, theme)
            toolsIn(tools, App(owner(door), nameOf(owner(door))), door)
        } catch (away: Problem) {
            note("An app didn't tell its tools", away)
            emptyList()
        } catch (broken: JSONException) {
            note("An app told its tools in a way that can't be read", broken)
            emptyList()
        }
    }

    /** Hands the launcher's theme, by its [name], to every app that takes it. */
    fun shareTheme(name: String) = doors().forEach { giveTheme(it, name) }

    private fun giveTheme(door: String, name: String) {
        try {
            use(door, "set_theme", JSONObject().put("theme", name), looks = false)
            themes[door] = name
        } catch (no: Problem) {
            note("An app didn't take the theme", no)
        }
    }

    internal fun doors(): List<String> = packages.queryIntentContentProviders(Intent(ACTION), 0).map { it.providerInfo }.filter { isOurs(it.packageName) }.map { it.authority }

    private fun toolsOf(door: String): JSONObject = ask(door, toolsRequest(version()))

    fun use(tool: AppTool, values: Map<String, String>): AppAnswer = use(tool.door, tool.tool.name, argumentsOf(tool, values), tool.looks)

    /** What the app behind [door] answers to [message]. */
    internal fun ask(door: String, message: JSONObject): JSONObject = nameOf(owner(door)).let { app -> resultOf(send(door, message) ?: throw Problem("$app gave no answer."), app) }

    /** Tells the app behind [door] something that needs no answer. */
    internal fun tell(door: String, message: JSONObject) { send(door, message) }

    /** Has the app behind [door] do the tool called [name], for the ringing call [callId] if it is given. One that changes something is never sent twice: nobody could tell whether the first one worked. */
    fun use(door: String, name: String, arguments: JSONObject, looks: Boolean, callId: String = ""): AppAnswer {
        val app = nameOf(owner(door))
        val answer = send(door, callRequest(name, arguments, version(), if (looks) "" else UUID.randomUUID().toString(), callId))
            ?: throw Problem(if (looks) "$app gave no answer." else "$app gave no answer, so nobody can tell whether that was done. Look in $app before you try again.")
        val files = filesOf(answer)
        val result = try { resultOf(answer, app) } catch (failed: Problem) { files.forEach(ParcelFileDescriptor::close); throw failed }
        return AppAnswer(textOf(result), dataOf(result).toString(), namesOf(result, files.size).zip(files) { (name, type), file -> Attachment(name, type, ParcelFileDescriptor.AutoCloseInputStream(file).use { it.readBytes() }) })
    }

    /** What comes back from [door], or null when the app stopped in the middle of it. */
    private fun send(door: String, message: JSONObject): Bundle? {
        val owner = owner(door)
        if (!isOurs(owner) && !isMailDaemon(owner)) throw Problem("The ${nameOf(owner)} on this phone isn't the real one, so the launcher doesn't use it.")
        return try {
            context.contentResolver.call(door, "mcp", null, Bundle().apply { putString("message", message.toString()) })
        } catch (refused: SecurityException) {
            throw Problem("${nameOf(owner)} didn't let this launcher in.", cause = refused)
        } catch (gone: IllegalArgumentException) {
            throw Problem(OFF, cause = gone)
        } catch (fault: RuntimeException) {
            note("${nameOf(owner)} had a fault", fault)
            null
        }
    }

    internal fun owner(door: String): String = packages.resolveContentProvider(door, 0)?.packageName ?: throw Problem(OFF)

    private fun nameOf(id: String): String = try { packages.getApplicationLabel(packages.getApplicationInfo(id, 0)).toString() } catch (_: PackageManager.NameNotFoundException) { id }

    /** Another app could take a name, but not a signature. */
    private fun isOurs(id: String) = packages.checkSignatures(context.packageName, id) == PackageManager.SIGNATURE_MATCH

    private fun isMailDaemon(id: String) = id == MAILDAEMON && packages.hasSigningCertificate(id, MAILDAEMON_KEY.chunked(2).map { it.toInt(16).toByte() }.toByteArray(), PackageManager.CERT_INPUT_SHA256)

    internal fun version() = packages.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    @Suppress("DEPRECATION") // The new way is for Android 13 and later, and does the same.
    private fun filesOf(answer: Bundle): List<ParcelFileDescriptor> = answer.getParcelableArrayList<ParcelFileDescriptor>("files").orEmpty()

    private companion object {
        const val ACTION = "io.github.abnormisdictum.TOOLS"
        const val MAILDAEMON = "io.github.abnormisdictum.maildaemon"
        const val MAILDAEMON_KEY = "aff9f629f19d9c9822a4b7e32c0807a56ca61b7ddc33a1d8680a1f08db3720dd"
        const val OFF = "That app isn't there, or the launcher isn't switched on in it. Look for the launcher in that app's settings."
    }
}
