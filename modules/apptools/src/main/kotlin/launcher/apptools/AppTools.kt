package launcher.apptools

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.ParcelFileDescriptor
import java.util.UUID
import launcher.contracts.App
import launcher.contracts.AppAnswer
import launcher.contracts.AppReply
import launcher.contracts.AppTool
import launcher.contracts.Problem
import launcher.contracts.Said
import org.json.JSONException
import org.json.JSONObject

/**
 * Uses the tools of other apps on this phone. The messages have the format of MCP, but go only from app to app, through
 * Android's own call: nothing outside the phone can reach them. Calls can take minutes.
 */
class AppTools(private val context: Context, private val note: (String, Throwable) -> Unit) {
    private val packages = context.packageManager
    private val trust = Trust(context)

    /** The theme that each door took last. */
    private val themes = mutableMapOf<String, String>()

    /** What the apps lent the last time that they were asked. */
    private var before = emptyList<AppTool>()

    /**
     * What the apps lend now. One that fails doesn't hide the others, and keeps what it had. What an app that asks the person
     * itself no longer lends is still here, as switched off. An app that takes a theme gets the present [theme], if it hasn't yet.
     */
    @Synchronized fun all(theme: String): List<AppTool> {
        val doors = doors()
        val now = doors.flatMap { door -> lentBy(door, theme) ?: before.filter { it.door == door } }
        val gone = before.filter { old -> old.asks && now.none { it.door == old.door && it.tool.name == old.tool.name } && isInstalled(old.app.id) }
        return (now + gone.map { it.copy(on = false) }).also { before = it }
    }

    /** What the app behind [door] lends now; null when it doesn't tell. */
    private fun lentBy(door: String, theme: String): List<AppTool>? = try {
        val tools = ask(door, toolsRequest(version()))
        if (takesTheme(tools) && themes[door] != theme) giveTheme(door, theme)
        toolsIn(tools, App(owner(door), nameOf(owner(door))), door)
    } catch (away: Problem) {
        note("An app didn't tell its tools", away)
        null
    } catch (broken: JSONException) {
        note("An app told its tools in a way that can't be read", broken)
        null
    }

    /** Hands the launcher's theme, by its [name], to every app of its family. */
    fun shareTheme(name: String) = doors().filter { trust.isFamily(owner(it)) }.forEach { giveTheme(it, name) }

    private fun giveTheme(door: String, name: String) {
        try {
            use(door, "set_theme", JSONObject().put("theme", name), looks = false)
            themes[door] = name
        } catch (no: Problem) {
            note("An app didn't take the theme", no)
        }
    }

    /** The doors that are open now, of apps that are what they say. */
    internal fun doors(): List<String> = found(0)

    /** Whether there is any such app, also while all is switched off in it. */
    internal fun hasApps(): Boolean = found(PackageManager.MATCH_DISABLED_COMPONENTS).isNotEmpty()

    private fun found(also: Int) = packages.queryIntentContentProviders(Intent(ACTION), also).map { it.providerInfo }.filter { trust.trusts(it.packageName) }.map { it.authority }

    /** Has an app that leaves the question to the launcher do [tool], after the yes if it needs one. */
    fun use(tool: AppTool, values: Map<String, String>): AppAnswer = use(tool.door, tool.tool.name, argumentsOf(tool, values), tool.looks)

    /** Has an app that asks the person itself do [tool], in the chat with this mark. It may have a question first. */
    fun open(tool: AppTool, values: Map<String, String>, chat: String): AppReply =
        if (isOpen(tool.door)) pass(tool, openRequest(tool.tool.name, argumentsOf(tool, values), version(), chat)) else denied(tool)

    /** Gives that app what the person [said] to its question with this [code]. The tool, values and chat are those from before. */
    fun answer(tool: AppTool, values: Map<String, String>, chat: String, code: String, said: Said): AppAnswer {
        if (!isOpen(tool.door)) return denied(tool)
        val reply = pass(tool, answerRequest(tool.tool.name, argumentsOf(tool, values), version(), chat, code, said))
        return reply as? AppAnswer ?: throw Problem("${tool.app.label} asked again after the answer, so nothing was done.")
    }

    private fun pass(tool: AppTool, message: JSONObject): AppReply {
        val answer = send(tool.door, message) ?: return AppAnswer(silence(tool.app.label, tool.looks))
        return replyOf(answer, tool.app.label, contentOf(answer))
    }

    /** With its door shut, an app can't say this itself. */
    private fun denied(tool: AppTool): AppAnswer =
        if (isInstalled(tool.app.id)) AppAnswer("Access denied. The user has switched off “${tool.title}” in ${tool.app.label}. Do not try again or look for another way. Tell the user.", refused = true)
        else throw Problem("${tool.app.label} isn't on this phone any more.")

    /** What the app behind [door] answers to [message]. */
    internal fun ask(door: String, message: JSONObject): JSONObject = nameOf(owner(door)).let { app -> resultOf(send(door, message) ?: throw Problem("$app gave no answer."), app) }

    /** Tells the app behind [door] something, and gives back what it says to that, if anything. */
    internal fun tell(door: String, message: JSONObject): String = send(door, message)?.getString("message").orEmpty()

    /** Has the app behind [door] do the tool called [name], for the ringing call [callId] if it is given. One that changes something is never sent twice: nobody could tell whether the first one worked. */
    fun use(door: String, name: String, arguments: JSONObject, looks: Boolean, callId: String = ""): AppAnswer {
        val app = nameOf(owner(door))
        val answer = send(door, callRequest(name, arguments, version(), if (looks) "" else UUID.randomUUID().toString(), callId)) ?: throw Problem(silence(app, looks))
        val files = contentOf(answer)
        return answerOf(resultOf(answer, app), files)
    }

    private fun silence(app: String, looks: Boolean) = if (looks) "$app gave no answer." else "$app gave no answer, so nobody can tell whether that was done. Look in $app before you try again."

    /** What comes back from [door], or null when the app stopped in the middle of it. */
    private fun send(door: String, message: JSONObject): Bundle? {
        val owner = owner(door)
        if (!trust.trusts(owner)) throw Problem("The ${nameOf(owner)} on this phone isn't the real one, so the launcher doesn't use it.")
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

    private fun isOpen(door: String) = packages.resolveContentProvider(door, 0) != null

    private fun nameOf(id: String): String = try { packages.getApplicationLabel(packages.getApplicationInfo(id, 0)).toString() } catch (_: PackageManager.NameNotFoundException) { id }

    private fun isInstalled(id: String): Boolean = try { packages.getApplicationInfo(id, 0).enabled } catch (_: PackageManager.NameNotFoundException) { false }

    internal fun version() = packages.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    /** What is in the files that came with [answer]. They are closed after this. */
    private fun contentOf(answer: Bundle): List<ByteArray> = filesOf(answer).map { file -> ParcelFileDescriptor.AutoCloseInputStream(file).use { it.readBytes() } }

    @Suppress("DEPRECATION") // The new way is for Android 13 and later, and does the same.
    private fun filesOf(answer: Bundle): List<ParcelFileDescriptor> = answer.getParcelableArrayList<ParcelFileDescriptor>("files").orEmpty()

    private companion object {
        const val ACTION = "io.github.abnormisdictum.TOOLS"
        const val OFF = "That app isn't there, or the launcher isn't switched on in it. Look for the launcher in that app's settings."
    }
}
