package launcher.engine

import android.content.Context
import android.os.ParcelFileDescriptor
import java.io.File
import launcher.contracts.Problem
import launcher.contracts.Reader

/** The phone reading documents by itself, with the search model that [model] finds. [onStart] is told when that is loaded. */
class PhoneReader(private val context: Context, onStart: (String) -> Unit, private val model: () -> File?) : Reader {
    private val reader = Remote(context, ReaderService::class.java, "The search model", onStart, IReader.Stub::asInterface)

    /** One text at a time, so that a question needn't wait for a pile of documents. */
    override suspend fun read(texts: List<String>): List<FloatArray> = texts.map { meaning(it) }

    private suspend fun meaning(text: String): FloatArray {
        val file = model() ?: throw Problem("There is no search model on this phone yet. Get one in Knowledge settings.")
        checkFits(context, file)
        // A model that takes the place of another may have its name.
        val name = "${file.path} ${file.length()} ${file.lastModified()}"
        return reader.use { it.read(name, file, text) }
    }

    private fun IReader.read(name: String, file: File, text: String) = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { meaning(name, it, text.toByteArray()) }
}
