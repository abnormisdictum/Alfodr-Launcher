package launcher.apptools

import android.content.Context
import java.util.concurrent.ConcurrentHashMap
import launcher.contracts.Caller
import launcher.contracts.News
import launcher.contracts.Problem

/** Has other apps tell the launcher when something changes in them, and asks them what it is. The messages go through [tools]. */
class AppNews(private val context: Context, private val tools: AppTools, private val note: (String) -> Unit) {
    /** What was noted last about each app, so that the log says it once. */
    private val noted = ConcurrentHashMap<String, String>()

    /** Whether every app tells when its tools change. Older ones don't, so they have to be asked now and then. */
    @Volatile var tellsOfTools = false
        private set

    /** Asks every app to tell when its tools change, and of [wanted], as far as the person switched that on there. Each app keeps only the latest wish. The launcher's door is open while there is any such app. */
    fun follow(wanted: Set<String>) {
        val hasApps = tools.hasApps()
        if (hasApps != NewsDoor.isOpen(context)) NewsDoor.open(context, hasApps)
        tellsOfTools = tools.doors().map { follow(it, wanted) }.all { it }
    }

    /** Listens even to an app that offers none of [wanted] now, so that it tells when it does. Gives whether the app will tell of its tools. */
    private fun follow(door: String, wanted: Set<String>): Boolean = try {
        val there = newsOf(door)
        val heard = there.filter { it in wanted }
        val ofTools = tellsOfTools(tools.tell(door, listenRequest(heard, tools.version())))
        noteOnce(door, "It offers news of $there, and the launcher listens to $heard" + if (ofTools) " and to changes of its tools" else "")
        ofTools
    } catch (away: Problem) {
        noteOnce(door, "It doesn't tell its news: ${away.message}")
        false
    }

    /** Not every app has more news than that its tools changed. */
    private fun newsOf(door: String): List<String> = try { urisIn(tools.ask(door, resourcesRequest(tools.version()))) } catch (_: Problem) { emptyList() }

    private fun noteOnce(door: String, text: String) { if (noted.put(door, text) != text) note("$door: $text") }

    /** Who calls, now that [news] came; null when nobody does any more. Only the app that sent it is asked. */
    fun caller(news: News): Caller? = tools.doors().find { tools.owner(it) == news.app }?.let { door -> callerIn(tools.ask(door, readRequest(news.uri, tools.version())), door) }

    companion object {
        const val RINGING = "freewill://phone/ringing"

        /** In place of an address: the app has other news to offer than before. */
        const val OTHERS = LIST_CHANGED

        /** In place of an address: the app has other tools than before. */
        const val TOOLS = TOOLS_CHANGED
    }
}
