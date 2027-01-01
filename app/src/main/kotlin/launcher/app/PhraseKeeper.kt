package launcher.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import launcher.contracts.Action
import launcher.contracts.Blank
import launcher.contracts.Command
import launcher.contracts.Phrase
import launcher.contracts.PhraseDesk
import launcher.contracts.View

/** Understands fixed phrases if the person wants that, and lets them change the phrases. */
class PhraseKeeper(private val modules: Modules, private val upkeep: Upkeep, private val view: MutableStateFlow<View>) {

    /** The action that [words] ask for, or null when they fit no phrase or phrases are off. */
    fun understand(words: String): Action? = if (choices().fixedPhrases) meaning(words)?.second else null

    /** Tells what [words] would do, and does nothing. */
    fun tryOut(words: String) {
        val meant = meaning(words)?.first
        val tried = when {
            words.isBlank() -> ""
            meant == null -> "No phrase fits. This goes to your AI."
            else -> listOf(meant.command.title, meant.values.values.filter(String::isNotBlank).joinToString(", ")).filter(String::isNotEmpty).joinToString(": ") + if (meant.command.asks) ", after your yes" else ""
        }
        desk { it.copy(tried = tried) }
    }

    fun show() = desk { it.copy(phrases = all(), tried = "") }

    fun open(command: Command) = desk { it.copy(phrases = all(), command = command) }

    fun open(command: Command?, phrase: Phrase?) = desk { it.copy(phrases = all(), command = command, open = phrase, wrong = "") }

    fun check(phrase: Phrase) = desk { it.copy(wrong = wrongWith(phrase)) }

    /** Keeps [phrase] in place of the one that is open; false when something is wrong with it. */
    fun save(phrase: Phrase): Boolean {
        val wrong = wrongWith(phrase)
        val old = view.value.phraseDesk.open
        if (wrong.isEmpty()) keep(phrase.command) { all -> if (old in all) all.map { if (it == old) phrase else it } else all + phrase }
        desk { it.copy(wrong = wrong) }
        return wrong.isEmpty()
    }

    fun drop(phrase: Phrase) = keep(phrase.command) { it - phrase }

    /** Brings back the phrases that [command] came with. */
    fun reset(command: Command) = upkeep.choose { it.copy(phrases = it.phrases - command) }.also { show() }

    private fun keep(command: Command, change: (List<Phrase>) -> List<Phrase>) {
        val now = all().filter { it.command == command }
        upkeep.choose { it.copy(phrases = it.phrases + (command to change(now))) }
        show()
    }

    private fun meaning(words: String) = all().filter { it.command !in choices().commandsOff }.let { on -> modules.phrases.use { it.meanings(words, on) } }.firstNotNullOfOrNull { meant -> modules.phoneTools.use { it.command(meant) }?.let { meant to it } }

    /** What is wrong with [phrase], also when a value that it always has makes no sense. */
    private fun wrongWith(phrase: Phrase): String {
        val others = all().filter { it != view.value.phraseDesk.open }
        val wrong = modules.phrases.use { it.wrongWith(phrase, others) }
        if (wrong.isNotEmpty()) return wrong
        val here = view.value.apps.firstOrNull()?.let { mapOf(Blank.APP to it.label) }.orEmpty()
        val example = modules.phrases.use { it.example(phrase, here) }
        return if (modules.phoneTools.use { it.command(example) } == null) "The launcher doesn't understand ${phrase.fixed.values.joinToString(" or ") { "“$it”" }} here." else ""
    }

    private fun all(): List<Phrase> = modules.phrases.use { it.all(choices().phrases) }

    private fun choices() = modules.settings.use { it.read() }

    private fun desk(change: (PhraseDesk) -> PhraseDesk) = view.update { it.copy(phraseDesk = change(it.phraseDesk)) }
}
