package launcher.drawing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import launcher.contracts.CallAnswer
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.Ringing
import launcher.contracts.SayWho
import launcher.contracts.SettingsPage
import launcher.contracts.View

/** Who calls, and what can be done about it. */
@Composable
internal fun CallCard(ringing: Ringing, on: (Event) -> Unit) {
    Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(28.dp)).padding(20.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(14.dp)) {
        Text("${ringing.caller.name} is calling", Modifier.semantics { heading() }, style = Type.answer, color = LocalPalette.current.ink)
        if (ringing.caller.relation.isNotEmpty()) Text(ringing.caller.relation, style = Type.body, color = LocalPalette.current.soft)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WideButton("Pick up", Modifier.weight(1f), strong = true) { on(Event.AnswerRing(CallAnswer.PICK_UP)) }
            WideButton("Decline", Modifier.weight(1f)) { on(Event.AnswerRing(CallAnswer.DECLINE)) }
        }
        if (CallAnswer.DECLINE_AND_WRITE in ringing.answers) WideButton("Decline with a message", Modifier.fillMaxWidth()) { on(Event.AnswerRing(CallAnswer.DECLINE_AND_WRITE)) }
    }
}

/** When the launcher speaks up by itself because someone calls. */
@Composable
internal fun CallsPage(view: View, on: (Event) -> Unit) = PageOf("Calls", { on(Event.Go(Page.SETTINGS)) }) {
    val choices = view.choices
    Title("Say who it is")
    SayWho.entries.forEach { who -> nameOf(who).let { (name, about) -> ChoiceRow(name, about, who == choices.sayWho) { on(Event.Announce(who)) } } }

    Title("And listen for my answer")
    SwitchRow("After a call is announced", "For 6 seconds. Say pick up, decline, or decline with a message", choices.hearCalls) { on(Event.Choose(choices.copy(hearCalls = it))) }
    SwitchRow("Also while the phone is locked", "Anyone near the phone can answer too", choices.hearLocked) { on(Event.Choose(choices.copy(hearLocked = it))) }
    if (choices.tapOnly) Words("It doesn't listen now, because you chose to say yes by tap only.")
    SettingRow("Digital assistant", if (view.isAssistant) "Alfodr Launcher is your digital assistant" else "Choose Alfodr Launcher. Android lets only the assistant listen while another app is open", { on(Event.OpenSettings(SettingsPage.ASSISTANT)) })

    Words("This works with Gjallarhorn Phone, once you let it tell the launcher about calls in its own settings.")
    Words("The launcher stays silent in Do Not Disturb and during a call. You can add the tile “Say who calls” to Android's quick settings, or tell your assistant “always say who calls”.")
}

internal fun nameOf(who: SayWho) = when (who) {
    SayWho.ALWAYS -> "Always" to "Also on the phone's speaker, unless the phone is muted"
    SayWho.HEADSET -> "With a headset only" to "So nobody else hears the name. A car or speaker on Bluetooth counts too"
    SayWho.NEVER -> "Never" to "Your phone app still shows who calls"
}
