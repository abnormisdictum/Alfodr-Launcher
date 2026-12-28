package launcher.apptools

import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import launcher.contracts.News

/** Whoever makes the app a taker of news gets what comes through [NewsDoor], on the main thread. */
interface NewsTaker { fun take(news: News) }

/**
 * Where apps signed with the launcher's own key say that something changed in them. It is open only while the person wants that.
 * What comes in is nothing but an address: the launcher then asks the same app what is there. The app never waits.
 */
class NewsDoor : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val context = context ?: throw SecurityException("Not ready")
        val caller = callingPackage ?: throw SecurityException("Nobody")
        if (context.packageManager.checkSignatures(context.packageName, caller) != PackageManager.SIGNATURE_MATCH) throw SecurityException("Not for $caller")
        val uri = if (method == "mcp") changedIn(extras?.getString("message").orEmpty()) else null
        // The launcher may only just be starting for this.
        if (uri != null) Handler(Looper.getMainLooper()).post { (context.applicationContext as? NewsTaker)?.take(News(caller, uri)) }
        return Bundle.EMPTY
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0

    internal companion object {
        fun isOpen(context: Context) = context.packageManager.getComponentEnabledSetting(door(context)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

        fun open(context: Context, on: Boolean) = context.packageManager.setComponentEnabledSetting(
            door(context),
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )

        private fun door(context: Context) = ComponentName(context, NewsDoor::class.java)
    }
}
