package launcher.timers

import java.io.File
import launcher.contracts.RunningTimer
import org.json.JSONArray
import org.json.JSONObject

/** Keeps the timers in [file], so that they outlive the launcher. The launcher and what rings use it at the same time. */
internal class TimerFile(private val file: File) {
    /** A file that can't be read counts as empty. */
    fun all(): List<RunningTimer> = synchronized(LOCK) { runCatching { JSONArray(file.readText()).let { list -> List(list.length()) { timer(list.getJSONObject(it)) } } }.getOrDefault(emptyList()) }

    fun change(how: (List<RunningTimer>) -> List<RunningTimer>) = synchronized(LOCK) {
        file.parentFile?.mkdirs()
        file.writeText(JSONArray(how(all()).map(::json)).toString())
    }

    private fun json(timer: RunningTimer) = JSONObject().put("ends", timer.ends).put("seconds", timer.seconds).put("label", timer.label)

    private fun timer(from: JSONObject) = RunningTimer(from.getLong("ends"), from.getInt("seconds"), from.getString("label"))

    private companion object {
        val LOCK = Any()
    }
}
