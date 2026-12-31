package launcher.extractor

import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.IOException
import launcher.contracts.PAGE_END
import launcher.contracts.Problem

/** The words of the PDF in [bytes], with [PAGE_END] between two pages. */
internal fun pdfText(name: String, bytes: ByteArray): String = try {
    PDDocument.load(bytes, "", null, null, MemoryUsageSetting.setupMixed(MOST_IN_MEMORY)).use { document ->
        val stripper = PDFTextStripper().apply { lineSeparator = "\n"; pageEnd = "" }
        // One by one, as the library leaves out empty pages, and then the numbers of the others would be wrong.
        (1..document.numberOfPages).joinToString("$PAGE_END") { page -> stripper.apply { startPage = page; endPage = page }.getText(document).replace(PAGE_END, '\n') }
    }
} catch (locked: InvalidPasswordException) {
    throw Problem("$name is locked with a password. Save a copy without one, and add that.", cause = locked)
} catch (damaged: IOException) {
    throw Problem("$name can't be read. The PDF may be damaged, or locked with a certificate.", cause = damaged)
} catch (damaged: RuntimeException) { // what the library throws at some damaged files
    throw Problem("$name can't be read. The PDF may be damaged, or locked with a certificate.", cause = damaged)
}

/** What a large PDF needs beyond this goes into a file in the app's cache, until it is read. */
private const val MOST_IN_MEMORY = 50_000_000L
