package launcher.drawing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.Update
import launcher.contracts.View

@Composable
internal fun UpdatesPage(view: View, on: (Event) -> Unit) = PageOf("Updates", { on(Event.Go(Page.SETTINGS)) }) {
    fun look(every: Int) = on(Event.Choose(view.choices.copy(lookEvery = every, nextLook = 0)))
    val every = view.choices.lookEvery
    SwitchRow("Look for new versions", "On GitHub, while you use the launcher. Nothing is downloaded until you say so", every > 0) { look(if (it) HOUR else NEVER) }
    DropDown("How often", if (every > 0) "Every ${every(every)}" else "Never", LENGTHS.map { "Every ${every(it)}" } + "Never") { look(LENGTHS.getOrElse(it) { NEVER }) }
    WideButton("Look now", Modifier.fillMaxWidth()) { on(Event.LookForUpdate) }
    if (view.notice.isNotEmpty()) Text(view.notice, style = Type.body, color = LocalPalette.current.accent)
    Words("New versions come from the launcher's own page on GitHub. That is a connection besides your server, so it is off until you turn it on. GitHub sees your internet address, but nothing about you is sent along.")
}

/** 60 as "hour", 120 as "2 hours": what comes after "every". */
internal fun every(minutes: Int) = inWords(minutes).removePrefix("1 ")

private const val NEVER = 0
private const val HOUR = 60

/** Asks above everything else whether to take a newer version. A tap beside it changes nothing. */
@Composable
internal fun UpdateDialog(update: Update, on: (Event) -> Unit) = Dialog({ on(Event.LeaveUpdate) }, DialogProperties(dismissOnClickOutside = false)) {
    Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(28.dp)).verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(16.dp)) {
        Title("Version ${update.release.version} is here")
        val percent = update.percent
        if (percent == null) Question(update, on) else Progress(percent, on)
    }
}

@Composable
private fun Question(update: Update, on: (Event) -> Unit) {
    if (update.problem.isEmpty()) Words("The download is ${size(update.release.bytes)}. The launcher closes for a moment while Android installs it. The first time, Android asks whether the launcher may install updates.")
    else Text(update.problem, style = Type.body, color = LocalPalette.current.accent)
    WideButton(if (update.problem.isEmpty()) "Update" else "Try again", Modifier.fillMaxWidth(), strong = true) { on(Event.TakeUpdate) }
    WideButton("Not today", Modifier.fillMaxWidth()) { on(Event.LeaveUpdate) }
}

@Composable
private fun Progress(percent: Int, on: (Event) -> Unit) {
    Words(if (percent < 100) "Downloading, $percent%" else "Installing")
    LinearProgressIndicator({ percent / 100f }, Modifier.fillMaxWidth(), color = LocalPalette.current.accent, trackColor = LocalPalette.current.line)
    WideButton("Stop", Modifier.fillMaxWidth()) { on(Event.LeaveUpdate) }
}
