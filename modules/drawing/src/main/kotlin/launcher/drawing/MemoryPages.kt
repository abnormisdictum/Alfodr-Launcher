package launcher.drawing

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import launcher.contracts.Event
import launcher.contracts.Learns
import launcher.contracts.Note
import launcher.contracts.Page
import launcher.contracts.Source
import launcher.contracts.View

/** Everything the agents remember. A tap on one opens it, the cross forgets it. */
@Composable
internal fun MemoryPage(view: View, on: (Event) -> Unit) = PageOf("Memory", { on(Event.Go(Page.SETTINGS)) }) {
    val choices = view.choices
    var wanted by rememberSaveable { mutableStateOf("") }
    SwitchRow("Keep memory", if (choices.keepsMemory) "Your agents use it. It is kept encrypted on this phone" else "Off: your agents neither read it nor add to it", choices.keepsMemory) { on(Event.Choose(choices.copy(keepsMemory = it))) }
    Told(view)
    if (view.notes.isEmpty()) Words("Nothing yet. Say “remember that the bins go out on Tuesday”, or add something yourself.")
    if (view.notes.size > FEW) OutlinedTextField(wanted, { wanted = it }, Modifier.fillMaxWidth(), label = { Text("Search what it remembers") }, textStyle = Type.body, singleLine = true)
    val found = view.notes.filter { it.text.contains(wanted.trim(), ignoreCase = true) }
    if (found.isEmpty() && view.notes.isNotEmpty()) Words("Nothing has that in it.")
    found.forEach { note -> SettingRow(note.text, "${dayOf(note)} · ${nameOf(note.source)}${onlyFor(note, view)}", { on(Event.OpenNote(note)) }) { RoundButton(Icons.close, "Forget: ${note.text}") { on(Event.DropNote(note)) } } }
    WideButton("Add something yourself", Modifier.fillMaxWidth(), strong = true) { on(Event.OpenNote()) }
    SettingRow("Memory settings", "Saving, sync, export", { on(Event.Go(Page.MEMORY_SETTINGS)) })
}

/** Where one memory is written or changed. */
@Composable
internal fun NotePage(view: View, on: (Event) -> Unit) {
    val note = view.note ?: return
    val known = view.notes.any { it.id == note.id }
    var text by rememberSaveable(note.id) { mutableStateOf(note.text) }
    var onlyFor by rememberSaveable(note.id) { mutableStateOf(note.onlyFor) }
    val agents = view.choices.agents
    PageOf(if (known) "Change this" else "Add to memory", { on(Event.Go(Page.MEMORY)) }) {
        OutlinedTextField(
            text, { text = it.take(MOST_IN_NOTE) }, Modifier.fillMaxWidth(), label = { Text("It remembers") }, placeholder = { Text("Such as: Bins go out on Tuesday night") }, textStyle = Type.body, minLines = 2,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        if (agents.size > 1 || onlyFor.isNotEmpty()) DropDown("Which agents may use it", if (onlyFor.isEmpty()) ALL else agents.find { it.id == onlyFor }?.let { "Only ${it.called}" } ?: GONE, listOf(ALL) + agents.map { "Only ${it.called}" }) { onlyFor = if (it == 0) "" else agents[it - 1].id }
        if (known) Words("${dayOf(note)}: ${nameOf(note.source)}." + if (note.before.isEmpty()) "" else " Before the last change: “${note.before}”.")
        Told(view)
        WideButton("Save", Modifier.fillMaxWidth(), strong = true) { if (text.isNotBlank()) on(Event.KeepNote(note.copy(text = text, onlyFor = onlyFor))) }
        if (known) WideButton("Forget this", Modifier.fillMaxWidth()) { on(Event.DropNote(note)) }
    }
}

@Composable
internal fun MemorySettingsPage(view: View, on: (Event) -> Unit) = PageOf("Memory settings", { on(Event.Go(Page.MEMORY)) }) {
    val choices = view.choices
    DropDown("When it learns something", nameOf(choices.learns), Learns.entries.map(::nameOf)) { on(Event.Choose(choices.copy(learns = Learns.entries[it]))) }
    Words("In a chat where it has read messages, mail or anything else that others wrote, it always asks you first.")
    Title("Your server")
    SwitchRow("Sync with LocalAI", if (choices.syncsMemory) "On: your server has the same memory" else "Off. Memory stays on this phone", choices.syncsMemory) { on(Event.SyncMemory(it)) }
    Words("When on, it works both ways: what you forget here is forgotten on the server too. The first time, both lists are put together. What only one agent may use is never sent. When you switch it off, the server keeps what it has.")
    Told(view)
    WideButton("Export to a file", Modifier.fillMaxWidth()) { on(Event.ExportMemory) }
    ForgetAll(choices.syncsMemory, on)
}

/** Asks once more, as nothing brings the memory back. */
@Composable
private fun ForgetAll(synced: Boolean, on: (Event) -> Unit) {
    var sure by rememberSaveable { mutableStateOf(false) }
    WideButton(if (!sure) "Forget everything" else if (synced) "Tap again to forget everything, here and on your server" else "Tap again to forget everything for good", Modifier.fillMaxWidth()) { if (sure) on(Event.ClearMemory); sure = !sure }
}

/** What an agent just learned, with the way to change it or take it back. */
@Composable
internal fun LearnedCard(note: Note, on: (Event) -> Unit) {
    Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(28.dp)).padding(20.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(14.dp)) {
        Column {
            Text("Remembered", style = Type.small, color = LocalPalette.current.soft)
            Text(note.text, style = Type.body, color = LocalPalette.current.ink)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WideButton("Change", Modifier.weight(1f)) { on(Event.OpenNote(note)) }
            WideButton("Forget", Modifier.weight(1f)) { on(Event.DropNote(note)) }
        }
    }
}

/** What went wrong, or was done. */
@Composable
internal fun Told(view: View) {
    if (view.notice.isNotEmpty()) Text(view.notice, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.body, color = LocalPalette.current.accent)
}

/** The memory in a few words, for the list of settings. */
internal fun stateOf(view: View): String = when {
    !view.choices.keepsMemory -> "Off"
    else -> (if (view.choices.syncsMemory) "On this phone and your server" else "On this phone") + " · " + when (view.notes.size) { 0 -> "nothing yet"; 1 -> "1 thing"; else -> "${view.notes.size} things" }
}

@Composable
private fun dayOf(note: Note) = DateUtils.getRelativeTimeSpanString(note.at, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString()

private fun onlyFor(note: Note, view: View) = if (note.onlyFor.isEmpty()) "" else " · only ${view.choices.agents.find { it.id == note.onlyFor }?.called ?: "a deleted agent"}"

private fun nameOf(source: Source) = when (source) {
    Source.ASKED -> "you asked for it"
    Source.CHAT -> "from a chat"
    Source.WRITTEN -> "you wrote it"
    Source.SERVER -> "from your server"
}

private fun nameOf(learns: Learns) = when (learns) {
    Learns.TELL -> "Save it and tell me"
    Learns.ASK -> "Ask me first"
    Learns.WHEN_ASKED -> "Only when I say “remember”"
}

private const val ALL = "All agents"
private const val GONE = "Only an agent that is gone"
private const val FEW = 5
private const val MOST_IN_NOTE = 500
