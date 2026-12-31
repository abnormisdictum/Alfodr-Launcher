package launcher.files

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.io.InputStream
import launcher.contracts.PickedFile
import launcher.contracts.Problem
import launcher.contracts.atMost

/** Handles the single files that the person picks or makes, and the clipboard. It can't look at any other file. */
class Files(private val context: Context) {

    /** An empty place for the camera's next photo. The last one is gone then. */
    fun placeForPhoto(): Uri {
        val file = File(context.cacheDir, "photo/photo.jpg").apply { parentFile?.mkdirs(); delete() }
        return FileProvider.getUriForFile(context, "${context.packageName}.photo", file)
    }

    /** What Android knows about the picked [file]. */
    fun about(file: Uri): PickedFile {
        val (name, size) = context.contentResolver.query(file, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) to it.getLong(1) else null } ?: (null to 0L)
        return PickedFile(name ?: "File", file.toString(), context.contentResolver.getType(file) ?: "application/octet-stream", size)
    }

    fun open(file: PickedFile): InputStream = reaching { context.contentResolver.openInputStream(Uri.parse(file.address)) } ?: throw Problem("That file can't be opened.")

    /** All of [file], if it is no larger than what a phone can read in one go. */
    fun whole(file: PickedFile): ByteArray = open(file).use { from -> reaching { from.atMost(MOST_BYTES) } } ?: throw Problem("${file.name} is too large: ${MOST_BYTES / 1_000_000} MB at most.")

    /** Writes [text] into the [file] that the person made for it. */
    fun save(text: String, file: Uri) = reaching { context.contentResolver.openOutputStream(file, "wt") }?.use { it.write(text.toByteArray()) } ?: throw Problem("That file can't be written.")

    fun copy(text: String) = context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Launcher", text))

    private fun <T> reaching(block: () -> T): T = try {
        block()
    } catch (failure: IOException) {
        throw Problem("That file can't be reached.", cause = failure)
    } catch (refused: SecurityException) {
        throw Problem("Android doesn't let the launcher at that file any more. Pick it again.", cause = refused)
    }

    private companion object {
        const val MOST_BYTES = 30_000_000
    }
}
