package launcher.apptools

import android.content.Context
import launcher.contracts.Caller
import launcher.contracts.News
import launcher.contracts.Problem

/** Has other apps tell the launcher when something changes in them, and asks them what it is. The messages go through [tools]. */
class AppNews(private val context: Context, private val tools: AppTools, private val note: (String, Throwable) -> Unit) {

    /** Asks every app to tell of [wanted], as far as the person switched it on there; with nothing wanted, to stop. Each app keeps only the latest wish. */
    fun follow(wanted: Set<String>) {
        if (wanted.isEmpty() && !NewsDoor.isOpen(context)) return
        NewsDoor.open(context, wanted.isNotEmpty())
        tools.doors().forEach { door -> try { if (wanted.isEmpty()) tools.tell(door, cancelNotice()) else follow(door, wanted) } catch (away: Problem) { note("An app doesn't tell its news", away) } }
    }

    private fun follow(door: String, wanted: Set<String>) {
        val there = urisIn(tools.ask(door, resourcesRequest(tools.version()))).filter { it in wanted }
        if (there.isNotEmpty()) tools.tell(door, listenRequest(there, tools.version()))
    }

    /** Who calls, now that [news] came; null when nobody does any more. Only the app that sent it is asked. */
    fun caller(news: News): Caller? = tools.doors().find { tools.owner(it) == news.app }?.let { door -> callerIn(tools.ask(door, readRequest(news.uri, tools.version())), door) }

    companion object {
        const val RINGING = "freewill://phone/ringing"

        /** In place of an address: the app has other news to offer than before. */
        const val OTHERS = LIST_CHANGED
    }
}
