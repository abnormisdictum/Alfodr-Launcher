package launcher.connection

import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import launcher.contracts.Problem
import launcher.contracts.WebPage
import launcher.contracts.atMost

/** The address of a web page as the person wrote it, also without "https://". Only a site at home may do without encryption. */
internal fun pageAddress(link: String): URL {
    val whole = link.trim().let { if ("://" in it) it else "https://$it" }.substringBefore('#')
    val address = runCatching { URI(URI(whole).toASCIIString()) }.getOrNull()
    if (address?.host == null || address.userInfo != null) throw Problem("That doesn't look like the address of a web page. Try one like https://example.com/manual")
    if (address.scheme != "https" && !(address.scheme == "http" && isAtHome(address.host))) throw Problem("The address must start with https://. Only a site on your home network can do without.")
    return address.toURL()
}

/** Where a page moved to from [from]. It must be the same site, as the person asked for no other. */
internal fun nextPage(from: URL, location: String?): URL {
    val next = pageAddress(runCatching { from.toURI().resolve(location.orEmpty()).toString() }.getOrDefault(""))
    if (site(next) != site(from)) throw Problem("That address leads on to ${next.host}. The launcher doesn't follow it there. If you want that page, add its own address.")
    return next
}

private fun site(address: URL) = address.host.lowercase().removePrefix("www.")

/** What [answer] brings from [address]. */
internal fun received(answer: HttpURLConnection, address: URL): WebPage {
    when (val code = answer.responseCode) {
        in 200..299 -> Unit
        401, 403 -> throw Problem("That site doesn't let the launcher read the page. It may need a sign-in.")
        404, 410 -> throw Problem("There is no page at that address.")
        else -> throw Problem("The page can't be fetched: the site answered $code.")
    }
    val bytes = answer.inputStream.use { it.atMost(MOST_BYTES) } ?: throw Problem("That page is too large: ${MOST_BYTES / 1_000_000} MB at most.")
    return WebPage(address.toString(), answer.contentType.orEmpty(), bytes)
}

private const val MOST_BYTES = 30_000_000
