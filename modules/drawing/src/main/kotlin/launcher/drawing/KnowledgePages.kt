package launcher.drawing

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import launcher.contracts.Agent
import launcher.contracts.Document
import launcher.contracts.DocumentCollection
import launcher.contracts.DocumentKind
import launcher.contracts.Event
import launcher.contracts.KNOWLEDGE
import launcher.contracts.Page
import launcher.contracts.PAGE_END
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
        Adding(view)
        if (view.adding.isEmpty()) WideButton("Add a PDF or text file", Modifier.fillMaxWidth(), strong = true) { on(Event.AddFile()) }
        if (view.adding.isEmpty()) WideButton("Add a web page", Modifier.fillMaxWidth()) { on(Event.Go(Page.WEB_PAGE)) }
        WideButton("Write a note", Modifier.fillMaxWidth()) { on(Event.ShowDocument()) }
        Words("PDF, text and Markdown files, read on this phone. A scanned PDF without text can't be read yet.")
        Title("This collection")
        NameButton("Rename it", collection.name, "Rename") { on(Event.RenameCollection(collection, it)) }
        SureButton("Delete it with all its documents", collection.id) { on(Event.DropCollection(collection)) }
    }
}

/** What is being added right now. */
@Composable
private fun Adding(view: View) {
    if (view.adding.isEmpty()) return
    Words("Adding ${view.adding}")
    LinearProgressIndicator(Modifier.fillMaxWidth(), color = LocalPalette.current.accent, trackColor = LocalPalette.current.line)
}

/** Where the person gives the address of a web page. */
@Composable
internal fun WebPagePage(view: View, on: (Event) -> Unit) {
    val collection = view.collection ?: return
    var address by rememberSaveable { mutableStateOf("") }
    var into by rememberSaveable { mutableStateOf(collection.id) }
    PageOf("Add a web page", { on(Event.Go(Page.COLLECTION)) }) {
        Words("This is outside your server. The launcher connects to the site to fetch the page, only when you press the button.")
        OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth(), label = { Text("Address") }, placeholder = { Text("https://") }, textStyle = Type.body, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        if (view.collections.size > 1) DropDown("Add it to", view.collections.find { it.id == into }?.name.orEmpty(), view.collections.map(DocumentCollection::name)) { into = view.collections[it].id }
        Told(view)
        Adding(view)
        if (view.adding.isEmpty()) WideButton("Fetch and add", Modifier.fillMaxWidth(), strong = true) { if (address.isNotBlank()) on(Event.AddPage(address, into)) }
        Words("Only the text of this one page is kept. Links aren't followed, and it is fetched again only when you ask. A page that needs a sign-in or scripts may come out empty.")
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
        Adding(view)
        if (view.adding.isEmpty()) NewText(document, on)
        if (known) SureButton(if (isNote) "Delete this note" else "Remove it from this phone", document.id) { on(Event.DropDocument(document)) }
        if (!isNote) FileText(kept)
    }
}

/** How to get a newer text for [document], if it isn't a note. */
@Composable
private fun NewText(document: Document, on: (Event) -> Unit) = when (document.kind) {
    DocumentKind.NOTE -> Unit
    DocumentKind.FILE, DocumentKind.PDF -> WideButton("Replace it with another file", Modifier.fillMaxWidth()) { on(Event.AddFile(document)) }
    DocumentKind.WEB -> {
        Words("From ${document.address}")
        WideButton("Fetch it again", Modifier.fillMaxWidth()) { on(Event.FetchAgain(document)) }
    }
}

/** The start of a file's [text]: all of a long one would be too much for one page. */
@Composable
private fun FileText(text: String) {
    Title("What your agents can read")
    SelectionContainer { Text(text.take(MOST_IN_NOTE).replace("$PAGE_END", "\n\n"), style = Type.body, color = LocalPalette.current.ink) }
    if (text.length > MOST_IN_NOTE) Words("The rest isn't shown here, but it is searched too.")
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

/** A button for what can't be taken back or takes long: it asks once more, with [again]. [of] is what it is about. */
@Composable
internal fun SureButton(text: String, of: String, again: String = "Tap again: this can't be taken back", onSure: () -> Unit) {
    var sure by rememberSaveable(of) { mutableStateOf(false) }
    WideButton(if (sure) again else text, Modifier.fillMaxWidth()) { if (sure) onSure(); sure = !sure }
}

@Composable
private fun about(document: Document): String {
    val day = DateUtils.getRelativeTimeSpanString(document.at, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString().replaceFirstChar(Char::lowercase)
    return when (document.kind) {
        DocumentKind.NOTE -> "A note · changed $day"
        DocumentKind.FILE -> "Text file · added $day"
        DocumentKind.PDF -> "PDF, ${if (document.pages == 1) "1 page" else "${document.pages} pages"} · added $day"
        DocumentKind.WEB -> "Web page · fetched $day"
    }
}

private fun counted(documents: Int) = if (documents == 1) "1 document" else "$documents documents"

private val SENTENCES = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
private const val GLANCE = 100
private const val MOST_IN_TITLE = 100
private const val MOST_IN_NOTE = 20_000
