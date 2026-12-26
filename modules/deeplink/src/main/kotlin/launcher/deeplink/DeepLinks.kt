package launcher.deeplink

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.Settings
import launcher.contracts.App
import launcher.contracts.Link
import launcher.contracts.Problem
import launcher.contracts.Shortcut

/** Opens one link or app. It says when nothing opened, but can't know what the person then does there. */
class DeepLinks(private val context: Context) {
    private val phone = context.getSystemService(LauncherApps::class.java)
    private val me = Process.myUserHandle()

    fun open(app: App) = opening(app.label) {
        val main = phone.getActivityList(app.id, me).firstOrNull() ?: throw Problem("${app.label} is no longer on this phone.")
        phone.startMainActivity(main.componentName, me, null, null)
    }

    fun open(shortcut: Shortcut) = opening(shortcut.app.label) { phone.startShortcut(shortcut.app.id, shortcut.id, null, null, me) }

    fun open(link: Link) = opening("An app for that") { context.startActivity(intent(link)) }

    /** The apps that can open [link], as far as Android lets the launcher see them. */
    fun appsFor(link: Link): List<App> = context.packageManager.run { queryIntentActivities(intent(link), PackageManager.MATCH_DEFAULT_ONLY).map { App(it.activityInfo.packageName, it.loadLabel(this).toString()) } }.filter { it.id != context.packageName }.distinctBy(App::id)

    /** Android's page about [app], where it can be removed. */
    fun about(app: App) = opening(app.label) { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.id, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    private fun opening(name: String, open: () -> Unit) = try {
        open()
    } catch (missing: ActivityNotFoundException) {
        throw Problem("$name isn't on this phone.", cause = missing)
    } catch (refused: SecurityException) {
        throw Problem("$name can't be opened from here.", cause = refused)
    } catch (refused: IllegalStateException) {
        throw Problem("$name can't be opened from here.", cause = refused)
    }

    private fun intent(link: Link): Intent = Intent(link.action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).apply {
        setDataAndType(link.address.ifEmpty { null }?.let(Uri::parse), link.type.ifEmpty { null })
        if (link.file.isNotEmpty()) {
            putExtra(Intent.EXTRA_STREAM, Uri.parse(link.file))
            // Android passes on the right to read the file only for what is in here.
            clipData = ClipData.newRawUri(null, Uri.parse(link.file))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (link.app.isNotEmpty()) setPackage(link.app)
        link.extras.forEach { (name, value) -> putValue(name, value) }
    }

    private fun Intent.putValue(name: String, value: Any) = when (value) {
        is Int -> putExtra(name, value)
        is Boolean -> putExtra(name, value)
        is List<*> -> if (value.firstOrNull() is Int) putIntegerArrayListExtra(name, ArrayList(value.filterIsInstance<Int>())) else putExtra(name, value.filterIsInstance<String>().toTypedArray())
        else -> putExtra(name, value.toString())
    }
}
