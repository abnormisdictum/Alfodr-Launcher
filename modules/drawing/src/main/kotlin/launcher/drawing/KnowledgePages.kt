package launcher.drawing

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import launcher.contracts.Agent
import launcher.contracts.Document
import launcher.contracts.DocumentCollection
import launcher.contracts.DocumentKind
import launcher.contracts.Event
import launcher.contracts.KNOWLEDGE
import launcher.contracts.Page
import launcher.contracts.Passage
import launcher.contracts.View
import launcher.contracts.collectionHere
import launcher.contracts.collectionOnServer

/** All collections of documents, on this phone and on the server. */
@Composable
internal fun KnowledgePage(view: View, on: (Event) -> Unit) = PageOf("Knowledge", { on(Event.Go(Page.SETTINGS)) }) {
    Words("Documents your agents can search. Each agent may use all of them, or only those you choose on its page.")
    Told(view)
    Title("On this phone")
    if (view.collections.isEmpty()) Words("Nothing yet. A collection holds documents that belong together, such as household papers.")
    view.collections.forEach { SettingRow(it.name, "${counted(it.documents)} · works without your server", { on(Event.OpenCollection(it)) }) }
    NameButton("New collection", "", "Create", strong = true) { on(Event.NewCollection(it)) }
    if (view.choices.server != null) OnServer(view.serverCollections)
    SettingRow("Knowledge settings", "How it searches, delete all", { on(Event.Go(Page.KNOWLEDGE_SETTINGS)) })
}

@Composable
private fun OnServer(names: List<String>?) {
    Title("On your server")
    when {
        names == null -> Words("Your server doesn't tell now which collections it has.")
        names.isEmpty() -> Words("There are no collections in LocalAI.")
        else -> names.forEach { SettingRow(it, "LocalAI collection · needs your server", {}) }
    }
}

/** The documents in one collection. */
@Composable
internal fun CollectionPage(view: View, on: (Event) -> Unit) {
    val collection = view.collection ?: return
    PageOf(collection.name, { on(Event.Go(Page.KNOWLEDGE)) }) {
        Told(view)
        if (view.documents.isEmpty()) Words("No documents yet.")
        view.documents.forEach { document -> SettingRow(document.title, about(document), { on(Event.ShowDocument(document.id)) }) }
        WideButton("Add a text file", Modifier.fillMaxWidth(), strong = true) { on(Event.AddFile()) }
        WideButton("Write a note", Modifier.fillMaxWidth()) { on(Event.ShowDocument()) }
        Words("Text and Markdown files, read on this phone. Nothing is uploaded.")
        Title("This collection")
        NameButton("Rename it", collection.name, "Rename") { on(Event.RenameCollection(collection, it)) }
        SureButton("Delete it with all its documents", collection.id) { on(Event.DropCollection(collection)) }
    }
}

/** Where a document is read, moved or removed. The words of a note can be changed too. */
@Composable
internal fun DocumentPage(view: View, on: (Event) -> Unit) {
    val (document, kept) = view.document ?: return
    val isNote = document.kind == DocumentKind.NOTE
    var title by rememberSaveable(document.id) { mutableStateOf(document.title) }
    var text by rememberSaveable(document.id) { mutableStateOf(if (isNote) kept else "") }
    var into by rememberSaveable(document.id) { mutableStateOf(document.collection) }
    val known = kept.isNotEmpty()
    PageOf(if (known) document.title else "New note", { on(Event.Go(Page.COLLECTION)) }) {
        OutlinedTextField(title, { title = it.take(MOST_IN_TITLE) }, Modifier.fillMaxWidth(), label = { Text("Title") }, textStyle = Type.body, singleLine = true, keyboardOptions = SENTENCES)
        if (isNote) OutlinedTextField(text, { text = it.take(MOST_IN_NOTE) }, Modifier.fillMaxWidth(), label = { Text("Text") }, textStyle = Type.body, minLines = 5, keyboardOptions = SENTENCES)
        if (view.collections.size > 1) DropDown("Collection", view.collections.find { it.id == into }?.name.orEmpty(), view.collections.map(DocumentCollection::name)) { into = view.collections[it].id }
        Told(view)
        WideButton("Save", Modifier.fillMaxWidth(), strong = true) { on(Event.KeepDocument(document.copy(title = title, collection = into), if (isNote) text else kept)) }
        if (!isNote) WideButton("Replace it with another file", Modifier.fillMaxWidth()) { on(Event.AddFile(document)) }
        if (known) SureButton(if (isNote) "Delete this note" else "Remove it from this phone", document.id) { on(Event.DropDocument(document)) }
        if (!isNote) FileText(kept)
    }
}

/** The start of a file's [text]: all of a long one would be too much for one page. */
@Composable
private fun FileText(text: String) {
    Title("What your agents can read")
    SelectionContainer { Text(text.take(MOST_IN_NOTE), style = Type.body, color = LocalPalette.current.ink) }
    if (text.length > MOST_IN_NOTE) Words("The rest isn't shown here, but it is searched too.")
}

@Composable
internal fun KnowledgeSettingsPage(view: View, on: (Event) -> Unit) = PageOf("Knowledge settings", { on(Event.Go(Page.KNOWLEDGE)) }) {
    SettingRow("Database", "SQLite, packed into the app. It finds documents by their words", {})
    Words("Your documents stay in the launcher's own storage, where no other app can look. Before an AI on your server reads from them, you are asked. How often is set in Phone access.")
    Told(view)
    SureButton("Delete all documents from this phone", "all") { on(Event.ClearKnowledge) }
    Words("The files you added them from stay, and so does what is on your server.")
}

/** Which collections one agent may search. */
@Composable
internal fun AgentKnowledgePage(view: View, on: (Event) -> Unit) {
    val agent = view.agent ?: return
    PageOf("${agent.called}'s knowledge", { on(Event.Go(Page.AGENT)) }) {
        val uses = KNOWLEDGE !in agent.off
        SwitchRow("Uses knowledge", if (uses) "It may search what is chosen below, and new collections" else "It searches no documents", uses) { on(Event.KeepAgent(agent.copy(off = if (it) agent.off - KNOWLEDGE else agent.off + KNOWLEDGE))) }
        if (!uses) return@PageOf
        if (view.collections.isNotEmpty()) Title("On this phone")
        view.collections.forEach { ToolRow(agent, collectionHere(it.id), it.name, counted(it.documents), on) }
        if (!agent.onPhone && !view.serverCollections.isNullOrEmpty()) {
            Title("On your server")
            view.serverCollections.orEmpty().forEach { ToolRow(agent, collectionOnServer(it), it, "LocalAI collection", on) }
        }
        if (agent.onPhone) Words("An agent on this phone searches only the documents on this phone.")
    }
}

/** What [agent] may search, in a few words. */
internal fun knowledgeOf(agent: Agent, view: View): String {
    val off = view.collections.filter { collectionHere(it.id) in agent.off }.map { it.name } + if (agent.onPhone) emptyList() else collectionOnServer("").let { kind -> agent.off.filter { it.startsWith(kind) }.map { it.removePrefix(kind) } }
    return if (KNOWLEDGE in agent.off) "Off" else if (off.isEmpty()) "All collections" else "All collections but ${off.joinToString()}"
}

/** The documents that an agent found for the latest request, each with the passage. A tap opens it. */
@Composable
internal fun FoundCard(found: List<Passage>, on: (Event) -> Unit) {
    Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(28.dp)).padding(horizontal = 20.dp, vertical = 14.dp), Arrangement.spacedBy(4.dp)) {
        Text("Found in your documents", style = Type.small, color = LocalPalette.current.soft)
        found.forEach { SettingRow(it.source, start(it.text), { on(Event.ShowDocument(it.document)) }) }
    }
}

/** The first words of a passage, on one line. */
private fun start(text: String) = text.replace(Regex("\\s+"), " ").let { if (it.length > GLANCE) it.take(GLANCE).trimEnd() + "…" else it }

/** The collections on this phone in a few words, for the list of settings. */
internal fun inShort(collections: List<DocumentCollection>) = when (collections.size) {
    0 -> "Documents your agents can search"
    1 -> "1 collection on this phone"
    else -> "${collections.size} collections on this phone"
}

/** A button that asks for a name, [before] at first, and gives it when the person taps [done]. */
@Composable
private fun NameButton(text: String, before: String, done: String, strong: Boolean = false, onName: (String) -> Unit) {
    var open by rememberSaveable(before) { mutableStateOf(false) }
    var name by rememberSaveable(before) { mutableStateOf(before) }
    if (!open) return WideButton(text, Modifier.fillMaxWidth(), strong) { open = true }
    OutlinedTextField(name, { name = it.take(MOST_IN_TITLE) }, Modifier.fillMaxWidth(), label = { Text("Name of the collection") }, textStyle = Type.body, singleLine = true, keyboardOptions = SENTENCES)
    WideButton(done, Modifier.fillMaxWidth(), strong = true) { if (name.isNotBlank()) { open = false; onName(name) } }
}

/** A button for what can't be taken back: it asks once more. [of] is what it is about. */
@Composable
private fun SureButton(text: String, of: String, onSure: () -> Unit) {
    var sure by rememberSaveable(of) { mutableStateOf(false) }
    WideButton(if (sure) "Tap again: this can't be taken back" else text, Modifier.fillMaxWidth()) { if (sure) onSure(); sure = !sure }
}

@Composable
private fun about(document: Document): String {
    val day = DateUtils.getRelativeTimeSpanString(document.at, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString().replaceFirstChar(Char::lowercase)
    return if (document.kind == DocumentKind.NOTE) "A note · changed $day" else "Text file · added $day"
}

private fun counted(documents: Int) = if (documents == 1) "1 document" else "$documents documents"

private val SENTENCES = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
private const val GLANCE = 100
private const val MOST_IN_TITLE = 100
private const val MOST_IN_NOTE = 20_000
