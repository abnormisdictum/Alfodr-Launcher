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


    /** Asks every app to tell of [wanted], as far as the person switched it on there; with nothing wanted, to stop. Each app keeps only the latest wish. */
    fun follow(wanted: Set<String>) {
        if (wanted.isEmpty() && !NewsDoor.isOpen(context)) return
        NewsDoor.open(context, wanted.isNotEmpty())
        tools.doors().forEach { door -> noteOnce(door, try { if (wanted.isEmpty()) stop(door) else follow(door, wanted) } catch (away: Problem) { "It doesn't tell its news: ${away.message}" }) }
    }

    /** Listens even to an app that offers none of [wanted] now, so that it tells when it does. Gives what to note. */
    private fun follow(door: String, wanted: Set<String>): String {
        val there = urisIn(tools.ask(door, resourcesRequest(tools.version())))
        val heard = there.filter { it in wanted }
        tools.tell(door, listenRequest(heard, tools.version()))
        return "It offers news of $there, and the launcher listens to $heard"
    }

    private fun stop(door: String): String {
        tools.tell(door, cancelNotice())
        return "The launcher doesn't listen to its news"
    }

    private fun noteOnce(door: String, text: String) { if (noted.put(door, text) != text) note("$door: $text") }

    /** Who calls, now that [news] came; null when nobody does any more. Only the app that sent it is asked. */
    fun caller(news: News): Caller? = tools.doors().find { tools.owner(it) == news.app }?.let { door -> callerIn(tools.ask(door, readRequest(news.uri, tools.version())), door) }

    companion object {
        const val RINGING = "freewill://phone/ringing"

        /** In place of an address: the app has other news to offer than before. */
        const val OTHERS = LIST_CHANGED
    }
}
