package launcher.extractor

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import launcher.contracts.Extract
import launcher.contracts.Problem

/** Gets the words out of files and web pages: PDF, HTML and plain text. It opens nothing itself, and runs nothing that is in them. */
class Extractor(context: Context) {
    init { PDFBoxResourceLoader.init(context) }

    /** What can be read in [bytes] of this [type], as their source says. [name] is what the person knows them by. */
    fun read(name: String, type: String, bytes: ByteArray): Extract {
        val isPdf = isPdf(bytes)
        val found = when {
            isPdf -> Extract("", pdfText(name, bytes), isPdf = true)
            "html" in type -> webText(bytes, charsetOf(type), name)
            isText(bytes) -> Extract("", plainText(bytes, charsetOf(type)))
            else -> throw Problem("$name can't be read. PDF, text and Markdown files and web pages can.")
        }
        val text = clean(found.text)
        if (text.none(Char::isLetterOrDigit)) throw Problem(if (isPdf) "$name has no text, only pictures. Scanned PDFs can't be read yet." else "$name has no text.")
        if (text.length > MOST_LETTERS) throw Problem("$name has too much text: ${MOST_LETTERS / 1_000_000} million letters at most.")
        return Extract(clean(found.title).trim(), text, isPdf)
    }
}

/** The mark of a PDF may come a little after the start. */
private fun isPdf(bytes: ByteArray) = "%PDF-" in String(bytes, 0, minOf(bytes.size, 1024), Charsets.ISO_8859_1)

/** Text has no signs below the tab, and nearly everything else has. */
private fun isText(bytes: ByteArray) = bytes.none { it in 0..8 }

private fun plainText(bytes: ByteArray, charset: Charset?): String = try {
    (charset ?: Charsets.UTF_8).newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
} catch (older: CharacterCodingException) {
    bytes.toString(Charsets.ISO_8859_1)
}

/** The one in "text/html; charset=utf-8", if the phone knows it. */
private fun charsetOf(type: String): Charset? = CHARSET.find(type)?.let { runCatching { Charset.forName(it.groupValues[1]) }.getOrNull() }

/** [text] without signs that nobody sees: some are only for machines, and others can hide words from the person. */
private fun clean(text: String) = text.replace("\r\n", "\n").replace(UNSEEN, "")

private val CHARSET = Regex("(?i)charset=[\"']?([\\w.:-]+)")

/** All control signs but tab, line and page end; soft hyphens, marks of direction, and the invisible copies of letters. */
private val UNSEEN = Regex("[\\p{Cc}&&[^\\t\\n\\u000C]]|[\\u00AD\\u200B\\u200E\\u200F\\u202A-\\u202E\\u2060-\\u2069\\uFEFF]|[\\x{E0000}-\\x{E007F}]")
private const val MOST_LETTERS = 3_000_000
