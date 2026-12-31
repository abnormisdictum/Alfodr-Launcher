package launcher.extractor

import java.nio.charset.Charset
import launcher.contracts.Extract
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.select.NodeVisitor

/** The title and the words of the web page in [bytes]. Without a [charset], the page itself says which it has. */
internal fun webText(bytes: ByteArray, charset: Charset?, name: String): Extract {
    val page = Jsoup.parse(bytes.inputStream(), charset?.name(), "")
    page.select(NOT_FOR_READING).remove()
    return Extract(page.title().ifEmpty { name }, wordsIn(mainPart(page)))
}

/** What the page is about, without the menus around it. */
private fun mainPart(page: Document): Element {
    val main = page.selectFirst("main, [role=main]") ?: page.select("article").singleOrNull()
    if (main != null && main.text().length >= ENOUGH) return main
    return page.body().apply { select("header, footer, aside").remove() }
}

/** The words in [part], where each block has lines of its own. */
private fun wordsIn(part: Element): String {
    val text = StringBuilder()
    part.traverse(object : NodeVisitor {
        override fun head(node: Node, depth: Int) {
            if (node is TextNode) text.add(node)
            if (node is Element) text.begin(node)
        }
        override fun tail(node: Node, depth: Int) { if (node is Element) text.end(node) }
    })
    return text.lines().joinToString("\n") { it.trimEnd().replace(GAPS, " ").replace(FIRST_SPACE, "") }.replace(EMPTY_LINES, "\n\n").trim()
}

private fun StringBuilder.add(node: TextNode) {
    if (node.isLaidOut()) append(node.wholeText) else if (!node.isBlank || !endsWith('\n')) append(node.text())
}

private fun StringBuilder.begin(element: Element) {
    when (element.normalName()) {
        "br" -> append('\n')
        "td", "th" -> Unit
        in APART -> append("\n\n")
        else -> if (element.isBlock) newLine()
    }
    if (element.normalName() == "li") append("- ")
}

private fun StringBuilder.end(element: Element) {
    when (element.normalName()) {
        "td", "th" -> append(" | ")
        in APART -> append("\n\n")
        else -> if (element.isBlock) newLine()
    }
}

private fun StringBuilder.newLine() { if (!endsWith('\n')) append('\n') }

/** Whether the line ends in the page's source count, as in a listing. */
private fun TextNode.isLaidOut() = (parent() as? Element)?.closest("pre") != null

/** Menus and programs, and what the page itself hides from its readers. */
private const val NOT_FOR_READING = "script, style, noscript, template, svg, iframe, nav, select, textarea, dialog, [hidden], [aria-hidden=true], [style~=(?i)(display:\\s*none|visibility:\\s*hidden)]"
private val APART = setOf("p", "h1", "h2", "h3", "h4", "h5", "h6", "ul", "ol", "table", "pre", "blockquote")
private val GAPS = Regex("(?<=\\S)[ \\t\\u00A0]{2,}")
private val FIRST_SPACE = Regex("^ (?=\\S)")
private val EMPTY_LINES = Regex("\\n\\s*\\n")

/** Some pages mark an almost empty part as their main one. */
private const val ENOUGH = 200
