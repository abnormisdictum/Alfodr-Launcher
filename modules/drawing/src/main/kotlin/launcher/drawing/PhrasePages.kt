package launcher.drawing

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import launcher.contracts.Blank
import launcher.contracts.Command
import launcher.contracts.CommandGroup
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.Phrase
import launcher.contracts.View

/** The switch for all fixed phrases and, while it is on, every command with its phrases. */
@Composable
internal fun PhrasesPage(view: View, on: (Event) -> Unit) = PageOf("Fixed phrases", { on(Event.Go(Page.SETTINGS)) }) {
    val choices = view.choices
    Words("Phrases such as “set a timer for 9 minutes” that the launcher understands by itself, at once and without your AI.")
    SwitchRow("Use fixed phrases", if (choices.fixedPhrases) "What fits a phrase is done at once. The rest goes to your AI" else "Off: everything you say goes to your AI", choices.fixedPhrases) { on(Event.Choose(choices.copy(fixedPhrases = it))) }
    if (choices.fixedPhrases) Commands(view, on) else WhileOff()
}

@Composable
private fun WhileOff() {
    Title("While this is off")
    Words("Without your server, what you say only works if you put an AI on this phone, in Models and voice. Without one, not even “set a timer” works.")
    Words("All apps, your pinned apps, widgets and timers that already run are always there. Your phrases are kept.")
}

@Composable
private fun Commands(view: View, on: (Event) -> Unit) {
    var words by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(words, { words = it; on(Event.TryWords(it)) }, Modifier.fillMaxWidth(), label = { Text("Try it. Nothing is really done") }, textStyle = Type.body, singleLine = true)
    if (view.phraseDesk.tried.isNotEmpty()) Told(view.phraseDesk.tried)
    WideButton("Add a phrase of your own", Modifier.fillMaxWidth()) { on(Event.OpenPhrase(null)) }
    CommandGroup.entries.forEach { group ->
        Title(group.title)
        Command.entries.filter { it.group == group }.forEach { command -> CommandRow(command, view, on) }
    }
}

@Composable
private fun CommandRow(command: Command, view: View, on: (Event) -> Unit) {
    val phrases = view.phraseDesk.phrases.filter { it.command == command }
    Column(Modifier.fillMaxWidth().clickable { on(Event.OpenCommand(command)) }) {
        Column(Modifier.heightIn(min = 56.dp).padding(bottom = 10.dp), Arrangement.spacedBy(2.dp)) {
            Text(command.title, style = Type.strong, color = LocalPalette.current.ink)
            when {
                command in view.choices.commandsOff -> Text("Off: goes to your AI", style = Type.small, color = LocalPalette.current.soft)
                phrases.isEmpty() -> Text("No phrases: goes to your AI", style = Type.small, color = LocalPalette.current.soft)
                else -> PhraseText(phrases.first().words, Type.small, if (phrases.size > 1) "and ${phrases.size - 1} more" else "")
            }
        }
        HorizontalDivider(color = LocalPalette.current.line)
    }
}

/** The phrases of one command. */
@Composable
internal fun CommandPage(view: View, on: (Event) -> Unit) {
    val command = view.phraseDesk.command ?: return
    val off = view.choices.commandsOff
    PageOf(command.title, { on(Event.Go(Page.PHRASES)) }) {
        SwitchRow("Use these phrases", "Off: this goes through your AI", command !in off) { on(Event.Choose(view.choices.copy(commandsOff = if (it) off - command else off + command))) }
        Title("You can say")
        view.phraseDesk.phrases.filter { it.command == command }.forEach { phrase -> PhraseRow(phrase, on) }
        WideButton("Add a phrase", Modifier.fillMaxWidth(), strong = true) { on(Event.OpenPhrase(command)) }
        if (command in view.choices.phrases) WideButton("Back to the original phrases", Modifier.fillMaxWidth()) { on(Event.ResetCommand(command)) }
        if (command.asks) Words("This always waits for your yes, whatever the phrase says. That can't be switched off.")
    }
}

@Composable
private fun PhraseRow(phrase: Phrase, on: (Event) -> Unit) = Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).heightIn(min = 56.dp).clickable(onClickLabel = "Change it") { on(Event.OpenPhrase(phrase.command, phrase)) }, Alignment.CenterStart) { PhraseText(phrase.words, Type.body, always(phrase)) }
        RoundButton(Icons.close, "Remove “${phrase.words}”") { on(Event.DropPhrase(phrase)) }
    }
    HorizontalDivider(color = LocalPalette.current.line)
}

/** What a phrase always uses, for the blanks that it doesn't have. */
private fun always(phrase: Phrase) = phrase.fixed.entries.joinToString { (blank, value) -> "${blank.word}: $value" }

/** Where one phrase is written: for the command that is open, or for one that is chosen here. */
@Composable
internal fun PhrasePage(view: View, on: (Event) -> Unit) {
    val desk = view.phraseDesk
    val back = { on(Event.Go(if (desk.command == null) Page.PHRASES else Page.COMMAND)) }
    var command by rememberSaveable { mutableStateOf(desk.command ?: Command.VOLUME) }
    var typed by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(endingWith(desk.open?.words.orEmpty())) }
    val words = typed.text
    var fixed by rememberSaveable { mutableStateOf(desk.open?.fixed.orEmpty()) }
    val phrase = Phrase(command, words.trim(), fixed.filter { (blank, value) -> blank in open(command, words) && value.isNotBlank() }.mapValues { it.value.trim() })
    LaunchedEffect(phrase) { if (words.isNotBlank()) on(Event.CheckPhrase(phrase)) }
    PageOf(if (desk.command == null) "A phrase of your own" else "A phrase for “${command.title}”", back) {
        OutlinedTextField(typed, { if (it.text.length <= MOST_LETTERS) typed = it }, Modifier.fillMaxWidth(), label = { Text("When I say") }, textStyle = Type.body, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None))
        if (desk.command == null) DropDown("The launcher does", command.title, Command.entries.map(Command::title)) { command = Command.entries[it]; fixed = emptyMap() }
        BlankButtons(open(command, words)) { typed = endingWith("${words.trim()} [${it.word}]".trim()) }
        open(command, words).forEach { blank ->
            OutlinedTextField(fixed[blank].orEmpty(), { fixed = fixed + (blank to it.take(MOST_LETTERS)) }, Modifier.fillMaxWidth(), label = { Text(if (blank in command.needs) "Or always this ${blank.word}" else "Always this ${blank.word}, if you like") }, placeholder = { Text("Such as ${blank.example}") }, textStyle = Type.body, singleLine = true)
        }
        if (words.isNotBlank()) Told(desk.wrong.ifEmpty { "“${exampleOf(words)}” does this: ${command.title}" + phrase.fixed.values.joinToString("") { ", $it" } + if (command.asks) ", after your yes" else "" })
        Words("Capital letters, “please”, “the”, “a” and “my” make no difference.")
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            WideButton("Cancel", Modifier.weight(1f), onClick = back)
            WideButton("Save", Modifier.weight(1f), strong = true) { on(Event.SavePhrase(phrase)) }
        }
    }
}

/** [words] with the cursor after them, so that the person can go on writing. */
private fun endingWith(words: String) = TextFieldValue(words, TextRange(words.length))

/** The blanks of [command] that are not in [words]. */
private fun open(command: Command, words: String): List<Blank> = (command.needs + command.takes).filter { "[${it.word}]" !in words.lowercase() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlankButtons(blanks: List<Blank>, onPick: (Blank) -> Unit) {
    if (blanks.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Tap to put in a blank", style = Type.small, color = LocalPalette.current.soft)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blanks.forEach { blank -> Box(Modifier.heightIn(min = 48.dp).tinted().clickable(role = Role.Button) { onPick(blank) }.padding(horizontal = 18.dp), Alignment.Center) { Text(blank.word, style = Type.strong, color = LocalPalette.current.ink) } }
        }
    }
}

/** An answer that changes while the person writes. */
@Composable
private fun Told(text: String) = Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong, color = LocalPalette.current.accent)

/** [words] with their blanks as small tinted pieces, and something [after] them. A screen reader gets it as one sentence. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhraseText(words: String, style: TextStyle, after: String) {
    FlowRow(Modifier.semantics(mergeDescendants = true) { contentDescription = "$words $after".trim() }, Arrangement.spacedBy(5.dp), Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        piecesOf(words).forEach { piece ->
            if (piece.startsWith("[")) Text(piece.trim('[', ']'), Modifier.tinted().padding(horizontal = 9.dp, vertical = 1.dp), style = style.copy(fontWeight = Type.strong.fontWeight), color = LocalPalette.current.ink)
            else Text(piece, style = style, color = LocalPalette.current.ink)
        }
        if (after.isNotEmpty()) Text(after, style = Type.small, color = LocalPalette.current.soft)
    }
}

@Composable
private fun Modifier.tinted() = clip(RoundedCornerShape(10.dp)).background(LocalPalette.current.accent.copy(alpha = 0.16f))

/** [words] cut into blanks and what stands between them. */
internal fun piecesOf(words: String): List<String> = Regex("\\[[^\\]]*]|[^\\[]+|\\[").findAll(words).map { it.value.trim() }.filter(String::isNotEmpty).toList()

/** [words] with an example in each blank. */
internal fun exampleOf(words: String): String = Blank.entries.fold(words.trim()) { text, blank -> text.replace("[${blank.word}]", blank.example, ignoreCase = true) }

private const val MOST_LETTERS = 80
