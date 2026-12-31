package launcher.app

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri

/** An app's data that has nothing to tell. */
open class EmptyProvider(private val type: String? = null) : ContentProvider() {
    override fun onCreate() = true
    override fun query(uri: Uri, columns: Array<String>?, where: String?, values: Array<String>?, order: String?) = null
    override fun getType(uri: Uri): String? = type
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, where: String?, values: Array<String>?) = 0
    override fun update(uri: Uri, change: ContentValues?, where: String?, values: Array<String>?) = 0
}
