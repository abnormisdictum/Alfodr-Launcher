package launcher.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import launcher.contracts.Problem
import launcher.contracts.Release
import launcher.contracts.Update
import launcher.contracts.View

/** Keeps this app new: the connection manager asks GitHub and downloads, the releases module reads the answer, the installer hands the file to Android. */
class UpdateKeeper(private val modules: Modules, private val upkeep: Upkeep, private val view: MutableStateFlow<View>) {

    /** Looks when it is time to, as often as the person chose. Without a connection it is tried again within the hour, and nothing is said. */
    suspend fun lookWhenDue() {
        val choices = modules.settings.use { it.read() }
        val wait = choices.lookEvery * MINUTE_MS
        if (wait == 0L || view.value.update != null || choices.nextLook - System.currentTimeMillis() in 1..maxOf(wait, DAY_MS)) return
        rest(minOf(wait, HOUR_MS))
        try { if (!look()) rest(wait) } catch (problem: Problem) { modules.detail("No look for updates: ${problem.message}") }
    }

    /** Asks GitHub for a newer version, and shows it if there is one. */
    suspend fun look(): Boolean {
        val release = newest()
        if (release != null) show(Update(release))
        return release != null
    }

    private suspend fun newest(): Release? {
        val file = modules.installer.use { it.fileFor("newest.json") }
        val link = modules.releases.use { it.link }
        try {
            modules.connection.use { it.fetch(link, file, "") { _, _ -> } }
        } catch (away: Problem) {
            throw if (away.unreachable) Problem("GitHub can't be reached now. Please try again later.", cause = away) else away
        }
        return modules.releases.use { it.newer(file.readText()) }
    }

    /** Downloads the version that is shown and installs it. What goes wrong is shown in the same place. */
    suspend fun install() {
        val release = view.value.update?.release ?: return
        show(Update(release, percent = 0))
        try {
            val apk = modules.installer.use { it.fileFor("${release.version}.apk") }
            modules.connection.use { it.fetch(release.link, apk, release.print) { bytes, _ -> show(Update(release, percent = (100 * bytes / release.bytes).toInt().coerceAtMost(100))) } }
            modules.installer.use { it.install(apk, release) }
        } catch (problem: Problem) {
            show(Update(release, problem = problem.message))
        }
    }

    /** Takes the question off the screen. It comes back in a day. */
    fun later() {
        view.update { it.copy(update = null) }
        rest(DAY_MS)
    }

    private fun show(update: Update) = view.update { it.copy(update = update) }

    private fun rest(time: Long) = upkeep.choose { it.copy(nextLook = System.currentTimeMillis() + time) }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
        const val DAY_MS = 24 * HOUR_MS
    }
}
