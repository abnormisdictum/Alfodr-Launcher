package launcher.connection

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import launcher.contracts.Problem
import launcher.contracts.Refused
import launcher.contracts.Server
import launcher.contracts.ServerReply
import launcher.contracts.ToolServer
import launcher.contracts.Visit
import launcher.contracts.WebPage
import launcher.contracts.WebRequest

/**
 * Opens every connection the app makes. All of them go to the server that [server] names now, and
 * redirects are never followed, so nothing can lead anywhere else. The three exceptions are what the
 * person asked for on the settings pages: [fetch], for a model or a newer version of the launcher,
 * [page], for a web page that their agents should know, and [post], for a server with tools that they added.
 */
class ConnectionManager(private val server: () -> Server?) {
    private val visits = ConcurrentHashMap<String, Long>()

    /** Sends [request] and gives what [read] makes of the answer. It never sends twice. */
    suspend fun <T> send(request: WebRequest, read: (InputStream) -> T): T = withContext(Dispatchers.IO) {
        val to = server() ?: throw Problem("Connect to your LocalAI server first, in Settings.", unreachable = true)
        val connection = open(addressOf(to, request.path), to.apiKey, request.patienceMs).apply { requestMethod = request.method }
        whileWanted(connection) {
            request.body?.let { write(connection, it, request.type) }
            check(connection)
            connection.inputStream.use(read)
        }
    }

    /** Sends [message] to a [server] with tools, with these [headers] and its own key. [read] gets the answer, also when that is a no. It never sends twice. */
    suspend fun <T> post(server: ToolServer, message: ByteArray, headers: Map<String, String>, read: (ServerReply) -> T): T = withContext(Dispatchers.IO) {
        val connection = open(toolAddress(server), null, TOOL_MS).apply { requestMethod = "POST" }
        headers.forEach(connection::setRequestProperty)
        if (server.key.isNotEmpty()) connection.setRequestProperty("Authorization", "Bearer ${server.key}")
        var sent = false
        whileWanted(connection, { if (sent) Problem("${server.called} gave no answer, so nobody can tell whether anything was done.", cause = it) else unreached(it, server.called) }) {
            write(connection, message, "application/json")
            sent = true
            val code = connection.responseCode
            val body = (if (code < 400) connection.inputStream else connection.errorStream) ?: ByteArray(0).inputStream()
            body.use { read(ServerReply(code, connection.contentType.orEmpty(), connection.getHeaderField("Mcp-Session-Id").orEmpty(), it)) }
        }
    }

    /** The hosts the app was connected to, the latest first. */
    fun visits(): List<Visit> = visits.map { (host, at) -> Visit(host, at) }.sortedByDescending(Visit::at)

    /**
     * Downloads the file at [link] into [to], and goes on where an earlier try stopped. [print] is the
     * fingerprint it should have, if known; the one the file must have is given back, "" when nobody published one.
     */
    suspend fun fetch(link: String, to: File, print: String, onBytes: (Long, Long) -> Unit): String = withContext(Dispatchers.IO) {
        val own = server()?.takeIf { isOn(it, link) }
        var address = if (own != null) addressOf(own, link.removePrefix(root(own))) else fileAddress(link)
        var known = print
        repeat(MOST_HOPS) {
            val connection = open(address, own?.apiKey, FETCH_MS)
            // Without a fingerprint nobody could tell whether two halves belong together.
            if (known.isEmpty()) to.delete() else if (to.length() > 0) connection.setRequestProperty("Range", "bytes=${to.length()}-")
            val next = whileWanted(connection, ::stopped) {
                if (own == null && connection.responseCode in 300..399) nextAddress(address, connection.getHeaderField("Location")) else null.also { receive(connection, to, onBytes) }
            }
            known = known.ifEmpty { publishedPrint(connection) }
            address = next ?: return@withContext known
        }
        throw Problem("That link leads in circles.")
    }

    /** The web page at [link], without what it is made up with: nothing else on it is fetched. No site gets the server's key. */
    suspend fun page(link: String): WebPage = withContext(Dispatchers.IO) {
        var address = pageAddress(link)
        repeat(MOST_HOPS) {
            val connection = open(address, null, PAGE_MS).apply { setRequestProperty("Accept", "text/html, application/pdf, text/*;q=0.9, */*;q=0.1") }
            var page: WebPage? = null
            val next = whileWanted(connection, { unreached(it, "That site") }) {
                if (connection.responseCode in 300..399) nextPage(address, connection.getHeaderField("Location")) else null.also { page = received(connection, address) }
            }
            address = next ?: return@withContext page!!
        }
        throw Problem("That address leads in circles.")
    }

    /** Opens [address]. The person's server gets its [key], which may be empty. Anyone else has none. */
    private fun open(address: URL, key: String?, patienceMs: Int): HttpURLConnection {
        visits[address.host] = System.currentTimeMillis()
        return (address.openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = CONNECT_MS
            readTimeout = patienceMs
            // Android's own would tell strangers which phone this is.
            if (key == null) setRequestProperty("User-Agent", "Alfodr-Launcher")
            if (!key.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $key")
        }
    }

    private fun write(connection: HttpURLConnection, body: ByteArray, type: String) {
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", type)
        connection.outputStream.use { it.write(body) }
    }

    private fun check(connection: HttpURLConnection) {
        val code = connection.responseCode
        if (code !in 200..299) throw Refused(code, connection.errorStream?.use(::start).orEmpty())
    }

    /** The first part of an error page; the rest is of no use. */
    private fun start(page: InputStream) = CharArray(ERROR_LETTERS).let { letters -> String(letters, 0, page.reader().read(letters).coerceAtLeast(0)) }

    /** Runs [work], and closes [connection] the moment it is cancelled: a blocked read notices nothing else. */
    private suspend fun <T> whileWanted(connection: HttpURLConnection, problem: (IOException) -> Problem = ::problem, work: () -> T): T = coroutineScope {
        val closer = launch(start = CoroutineStart.UNDISPATCHED) { try { awaitCancellation() } finally { connection.disconnect() } }
        try {
            work()
        } catch (failure: IOException) {
            ensureActive() // closed because it is no longer wanted: that is no failure
            throw problem(failure)
        } finally {
            closer.cancel()
        }
    }

    private fun problem(failure: IOException) = when (failure) {
        is SSLException -> Problem("Couldn't connect securely to your server.", cause = failure)
        else -> Problem("Your server isn't answering.", unreachable = true, cause = failure)
    }

    private fun stopped(failure: IOException) = Problem("The download stopped. Start it again, and it goes on from there when it can.", unreachable = true, cause = failure)

    /** [who] begins a sentence. */
    private fun unreached(failure: IOException, who: String) = if (failure is SSLException) Problem("$who can't be reached securely.", cause = failure) else Problem("$who isn't answering.", unreachable = true, cause = failure)

    private companion object {
        const val PAGE_MS = 20_000
        const val TOOL_MS = 90_000
        const val FETCH_MS = 60_000
        const val MOST_HOPS = 5
        const val CONNECT_MS = 8_000
        const val ERROR_LETTERS = 4_000
    }
}
