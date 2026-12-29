package launcher.drawing

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.View

/** All that the agent is told besides the person's words: first what they may change, then what the launcher always adds. */
@Composable
internal fun AgentTextPage(view: View, on: (Event) -> Unit) = PageOf("What your agent is told", { on(Event.Go(Page.TALKING)) }) {
    val told = view.agentText
    val saved = view.choices.agentOpening
    var opening by rememberSaveable(told.opening, saved) { mutableStateOf(saved.ifEmpty { told.opening }) }
    Words("Your agent gets this from the launcher, besides the instructions you gave it in LocalAI.")

    Title("Yours to change")
    OutlinedTextField(
        opening, { opening = it.take(MOST_LETTERS) }, Modifier.fillMaxWidth(), label = { Text("At the start of a chat") }, textStyle = Type.body, minLines = 5,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
    WideButton("Save", Modifier.fillMaxWidth(), strong = true) { on(Event.Choose(view.choices.copy(agentOpening = changed(opening, told.opening)))); on(Event.Go(Page.TALKING)) }
    if (opening != told.opening) WideButton("Put the original back", Modifier.fillMaxWidth()) { opening = told.opening }
    Words("After a change, your agent begins a new chat. Whatever you write, calls and messages still wait for your yes.")

    Title("Always added")
    Words("This is how your agent uses the phone. It can't be changed, because the launcher understands no other way.")
    Fixed("At the start of a chat, after your text", told.atStart)
    if (view.choices.wishes.isNotEmpty()) Fixed("Then, from “How the AI treats you”", view.choices.wishes)
    Fixed("With each later request", told.later)
    if (view.choices.keepListening) Fixed("While a spoken conversation goes on", told.goingOn)
}

@Composable
private fun Fixed(whenTold: String, text: String) {
    Text(whenTold, style = Type.strong, color = LocalPalette.current.ink)
    Text(text, style = Type.small, color = LocalPalette.current.soft)
}

/** What to keep of [opening]: nothing when it is empty or the [original], so that a better one of a later version is used. */
internal fun changed(opening: String, original: String): String = opening.trim().let { if (it == original) "" else it }

private const val MOST_LETTERS = 4_000
