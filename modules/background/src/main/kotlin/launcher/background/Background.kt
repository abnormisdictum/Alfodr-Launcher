package launcher.background

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import java.io.IOException
import launcher.contracts.Problem

/** Keeps the picture that lies behind the home screen, as a copy of its own. The picture it came from may go. */
class Background(private val context: Context) {
    private val folder = File(context.filesDir, "background")

    /** Copies the [picture], no larger than a screen needs, and gives the copy's name. Every copy has a new one. */
    fun keep(picture: Uri): String {
        val copy = decoded(ImageDecoder.createSource(context.contentResolver, picture))
        val name = "${System.currentTimeMillis()}.jpg"
        folder.mkdirs()
        File(folder, name).outputStream().use { copy.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
        return name
    }

    /** The copy called [name]; null when it is gone. */
    fun picture(name: String): Bitmap? = File(folder, name).takeIf(File::isFile)?.let { decoded(ImageDecoder.createSource(it)) }

    /** Deletes every copy but the one called [name]. */
    fun keepOnly(name: String) = folder.listFiles().orEmpty().filter { it.name != name }.forEach { it.delete() }

    private fun decoded(source: ImageDecoder.Source): Bitmap = try {
        ImageDecoder.decodeBitmap(source) { decoder, about, _ ->
            // The picture's lightness is measured later, which needs its dots in ordinary memory.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            fitting(about.size.width, about.size.height).let { (wide, tall) -> decoder.setTargetSize(wide, tall) }
        }
    } catch (fault: IOException) {
        throw Problem("That picture can't be opened.", cause = fault)
    } catch (fault: SecurityException) {
        throw Problem("That picture can't be opened.", cause = fault)
    }

    private companion object {
        const val QUALITY = 92
    }
}

/** The size for a picture of [wide] by [tall] dots: as it is, or in the same shape with its longer side at [LONGEST]. */
internal fun fitting(wide: Int, tall: Int): Pair<Int, Int> {
    val share = minOf(1f, LONGEST / maxOf(wide, tall).toFloat())
    return (wide * share).toInt().coerceAtLeast(1) to (tall * share).toInt().coerceAtLeast(1)
}

internal const val LONGEST = 2400
