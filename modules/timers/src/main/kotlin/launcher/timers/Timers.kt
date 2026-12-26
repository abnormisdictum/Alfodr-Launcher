package launcher.timers

import java.io.File
import launcher.contracts.RunningTimer
import org.json.JSONArray
import org.json.JSONObject

/** Remembers, in [file], the timers that the launcher started. Android shows no app the timers of the clock app. */
class Timers(private val file: File) {
    /** Keeps [timer], and forgets those that ended more than a day before [now]. */
    fun add(timer: RunningTimer, now: Long) {
        file.parentFile?.mkdirs()
        file.writeText(JSONArray((all().filter { it.ends > now - DAY_MS } + timer).map(::json)).toString())
    }

    /** The timers that still run at [now], the first to end first; when none does, the one that ended last. */
    fun latest(now: Long): List<RunningTimer> {
        val some = all().filter { it.ends > now - DAY_MS }.sortedBy(RunningTimer::ends)
        return some.filter { it.ends > now }.ifEmpty { some.takeLast(1) }
    }

    /** A file that can't be read counts as empty. */
    private fun all(): List<RunningTimer> = runCatching { JSONArray(file.readText()).let { list -> List(list.length()) { timer(list.getJSONObject(it)) } } }.getOrDefault(emptyList())

    private fun json(timer: RunningTimer) = JSONObject().put("ends", timer.ends).put("seconds", timer.seconds).put("label", timer.label)

    private fun timer(from: JSONObject) = RunningTimer(from.getLong("ends"), from.getInt("seconds"), from.getString("label"))

    private companion object {
        const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
