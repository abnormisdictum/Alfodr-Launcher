package launcher.app

import android.app.Application
import kotlinx.coroutines.flow.MutableStateFlow
import launcher.apptools.NewsTaker
import launcher.contracts.Event
import launcher.contracts.News
import launcher.contracts.SayWho
import launcher.contracts.View
import launcher.tile.SayWhoKeeper

/** Holds what lives as long as the app does, so that turning the phone or leaving the screen loses nothing. */
class LauncherApp : Application(), NewsTaker, SayWhoKeeper {
    val view = MutableStateFlow(View())
    val phone by lazy { AndroidPhone(this) }
    val modules: Modules by lazy { Modules(this, view) { orchestrator.on(it) } }
    val orchestrator: Orchestrator by lazy { modules.logbook.use { it.watchCrashes() }; Orchestrator(modules, view, phone).also(Orchestrator::start) }

    override fun take(news: News) = orchestrator.take(news)

    override var sayWho: SayWho
        get() = modules.settings.use { it.read() }.sayWho
        set(who) = orchestrator.on(Event.Announce(who))
}
