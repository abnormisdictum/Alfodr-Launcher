package launcher.chooser

import launcher.contracts.Option
import launcher.contracts.Pick

/** Picks one of several SIM cards, apps, accounts or numbers, by fixed rules, and only then leaves it to the person. */
class Chooser {
    /** The first of these that gives one answer: what was [said], what the person [kept], what is [usual] on this phone, or a question. */
    fun pick(options: List<Option>, said: String = "", kept: String? = null, usual: String? = null): Pick {
        val meant = if (said.isBlank()) options else named(said, options)
        return when {
            meant.isEmpty() -> Pick.NotThere
            meant.size == 1 -> Pick.One(meant.single())
            else -> (meant.find { it.id == kept } ?: meant.find { it.id == usual })?.let(Pick::One) ?: Pick.Ask(meant)
        }
    }

    /** The options that [said] names: by the whole name, or else by all of its words that count. */
    private fun named(said: String, options: List<Option>): List<Option> {
        val wanted = words(said) - FILLERS
        return options.filter { words(it.label) == words(said) }.ifEmpty { options.filter { wanted.isNotEmpty() && words(it.label).containsAll(wanted) } }
    }

    private fun words(text: String) = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter(String::isNotEmpty).toSet()

    private companion object {
        val FILLERS = setOf("my", "the", "sim", "card", "app", "calendar", "account", "number", "phone")
    }
}
