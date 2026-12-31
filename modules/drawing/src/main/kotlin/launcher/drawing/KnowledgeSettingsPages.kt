package launcher.drawing

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import launcher.contracts.Event
import launcher.contracts.Kept
import launcher.contracts.Offer
import launcher.contracts.Page
import launcher.contracts.Reading
import launcher.contracts.Use
import launcher.contracts.View

/** How documents are found, and where they are read for that. */
@Composable
internal fun KnowledgeSettingsPage(view: View, on: (Event) -> Unit) = PageOf("Knowledge settings", { on(Event.Go(Page.KNOWLEDGE)) }) {
    SettingRow("Database", "SQLite, packed into the app", {})
    SwitchRow("Vector search add-on", "Also finds by meaning: “guarantee” for “warranty”. Off: finds by words only", view.choices.findsMeaning) { on(Event.FindMeaning(it)) }
    if (view.choices.findsMeaning) WithAddOn(view, on)
    Title("Your documents")
    Words("They stay in the launcher's own storage, where no other app can look. Before an AI on your server reads from them, you are asked. How often is set in Phone access.")
    Told(view)
    SureButton("Delete all documents from this phone", "all") { on(Event.ClearKnowledge) }
    Words("The files you added them from stay, and so does what is on your server.")
}

@Composable
private fun WithAddOn(view: View, on: (Event) -> Unit) {
    Title("With the add-on on")
    Where(view, on)
    if (view.choices.serverReads) ServerSearchModel(view, on)
    else SettingRow("Search model", searchModel(view)?.let { "${it.name} · on this phone" } ?: "None yet. Choose one to download", { on(Event.Go(Page.SEARCH_MODEL)) }) { Icon(Icons.next, null, tint = LocalPalette.current.soft) }
    view.reading?.let { Progress(it) }
    if ((view.reading?.read ?: 0) > 0) SureButton("Read all documents again", "again", "Tap again to read them all anew") { on(Event.ReadAgain) }
}

/** This phone or the server. The server gets every document to read, so that takes a second tap. */
@Composable
private fun Where(view: View, on: (Event) -> Unit) {
    var asks by rememberSaveable(view.choices.serverReads) { mutableStateOf(false) }
    DropDown("Where documents are read", if (view.choices.serverReads) ON_SERVER else ON_PHONE, listOf(ON_PHONE, ON_SERVER)) {
        if (it == 0) { asks = false; if (view.choices.serverReads) on(Event.LetRead(null)) } else asks = !view.choices.serverReads
    }
    if (!asks) return
    if (view.choices.server == null) return Words("Connect to your LocalAI server first, in Settings.")
    Words("Your server then receives the text of all your documents on this phone, and what your agents look for in them. This is in place of the search model on this phone, and every document is read again.")
    WideButton("Let my server read them", Modifier.fillMaxWidth(), strong = true) { on(Event.LetRead(view.choices.searchModel.ifEmpty { serverModels(view).firstOrNull().orEmpty() })) }
}

@Composable
private fun ServerSearchModel(view: View, on: (Event) -> Unit) {
    val models = serverModels(view)
    val chosen = view.choices.searchModel
    if (models.isEmpty()) SettingRow("Search model", chosen.ifEmpty { "Your server has no model for this yet. LocalAI calls it an embedding model" }, {})
    else DropDown("Search model", chosen.ifEmpty { "Not chosen yet" }, models) { on(Event.LetRead(models[it])) }
    Words("After a change, every document is read again. Until then it is found by its words.")
}

/** How far the search model is. */
@Composable
private fun Progress(reading: Reading) {
    Text(if (reading.problem.isEmpty()) howFar(reading) else reading.problem, style = Type.body, color = if (reading.problem.isEmpty()) LocalPalette.current.soft else LocalPalette.current.accent)
    if (reading.problem.isEmpty() && reading.read < reading.of) LinearProgressIndicator({ reading.read.toFloat() / reading.of }, Modifier.fillMaxWidth(), color = LocalPalette.current.accent, trackColor = LocalPalette.current.line)
}

internal fun howFar(reading: Reading) = when {
    reading.of == 0 -> "There are no documents to read yet."
    reading.read < reading.of -> "Reading your documents: ${reading.read} of ${reading.of} passages. What isn't read yet is found by its words."
    else -> "All your documents are read."
}

/** The search models for this phone, and where to download one from. */
@Composable
internal fun SearchModelPage(view: View, on: (Event) -> Unit) = PageOf("Search model", { on(Event.Go(Page.KNOWLEDGE_SETTINGS)) }) {
    val offers = view.offline.offers.filter { it.use == Use.SEARCH }
    val kept = searchModel(view)
    var name by rememberSaveable { mutableStateOf(kept?.name ?: offers.firstOrNull()?.name.orEmpty()) }
    val offer = offers.find { it.name == name } ?: offers.firstOrNull()
    Words("It reads your documents on this phone. Nothing downloads until you press the button. ${size(view.offline.free)} free.")
    Told(view)
    offers.forEach { ChoiceRow(it.name, listOfNotNull(size(it.bytes), it.about, "on this phone".takeIf { _ -> it.name == kept?.name }).joinToString(" · "), it == offer) { name = it.name } }
    if (offer != null) Source(offer, view, on)
    Downloads(view.offline.downloads, on)
    SwitchRow("Download over mobile data", "Otherwise only on Wi-Fi", view.choices.anyNetwork) { on(Event.Choose(view.choices.copy(anyNetwork = it))) }
    if (kept != null) SureButton("Remove ${kept.name} from this phone", kept.name, "Tap again to remove it") { on(Event.Drop(Use.SEARCH)) }
}

/** Where [offer] is downloaded from: its publisher, or an address that the person gives. */
@Composable
private fun Source(offer: Offer, view: View, on: (Event) -> Unit) {
    var elsewhere by rememberSaveable { mutableStateOf(false) }
    var link by rememberSaveable { mutableStateOf("") }
    Title("Download from")
    ChoiceRow("Hugging Face", "Connects to huggingface.co for this download", !elsewhere) { elsewhere = false }
    ChoiceRow("Another server", "You give the address of the file", elsewhere) { elsewhere = true }
    if (elsewhere) {
        OutlinedTextField(link, { link = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Address of the .gguf file") }, placeholder = { Text("https://") }, textStyle = Type.body, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        view.offline.onServer.filter { it.name.endsWith(".gguf") }.forEach { SettingRow(it.name, "In the folder Models on your server", { link = it.link }) }
        Words("Nobody can tell whether a file from elsewhere was changed, so use only a server you trust.")
    }
    val kept = searchModel(view)
    if (kept != null) Words("The phone keeps one search model. A new one takes the place of ${kept.name}, and then reads all your documents again. Until that is done, they are found by their words.")
    // From elsewhere, it may be packed in another way than the one with the known fingerprint.
    val wanted = if (elsewhere) offer.copy(link = link, bytes = 0, print = "") else offer
    val going = view.offline.downloads.any { it.offer.id == wanted.id }
    if (!going && (link.isNotEmpty() || !elsewhere)) WideButton(if (elsewhere) "Download from there" else "Download ${size(offer.bytes)}", Modifier.fillMaxWidth(), strong = true) { on(Event.Fetch(wanted)) }
}

private fun searchModel(view: View): Kept? = view.offline.kept.find { it.use == Use.SEARCH }

private fun serverModels(view: View) = view.check.models.filter { Use.SEARCH in it.uses }.map { it.id }

private const val ON_PHONE = "On this phone"
private const val ON_SERVER = "On your LocalAI server"
