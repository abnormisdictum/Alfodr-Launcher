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
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import launcher.contracts.PickedFile
import launcher.contracts.Problem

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

    /** The words in [file], if it is plain text. */
    fun text(file: PickedFile): String {
        val bytes = open(file).use { from -> reaching { start(from, MOST_BYTES + 1) } }
        if (bytes.size > MOST_BYTES) throw Problem("${file.name} is too large: ${MOST_BYTES / 1_000_000} MB at most.")
        // Text has no signs below the tab, and nearly everything else has.
        if (bytes.any { it in 0..8 } || bytes.decodeToString(0, minOf(bytes.size, 5)) == "%PDF-") throw Problem("${file.name} isn't plain text. For now, only text files can be read, such as .txt and .md.")
        return try {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
        } catch (older: CharacterCodingException) {
            bytes.toString(Charsets.ISO_8859_1)
        }
    }

    /** The first [most] bytes, or all if there are fewer. */
    private fun start(from: InputStream, most: Int): ByteArray {
        val bytes = ByteArray(most)
        var size = 0
        while (size < most) size += from.read(bytes, size, most - size).also { if (it < 0) return bytes.copyOf(size) }
        return bytes
    }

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
        const val MOST_BYTES = 2_000_000
    }
}
