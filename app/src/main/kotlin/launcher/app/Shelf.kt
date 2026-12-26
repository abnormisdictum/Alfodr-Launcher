package launcher.app

import launcher.contracts.Problem

/** Gives what was read in this chat short names, such as "event 3", so that an AI can say exactly which one it means. */
class Shelf {
    private val named = mutableMapOf<String, Any>()

    /** The mark behind a line about [thing], with its name. The same thing keeps its name. */
    fun mark(kind: String, thing: Any): String {
        val name = named.entries.find { it.value == thing }?.key ?: "$kind ${named.keys.count { it.startsWith("$kind ") } + 1}".also { named[it] = thing }
        return " [$name]"
    }

    /** What [name] stands for, or null when nothing has that name. */
    fun find(name: String): Any? = named[name.trim(' ', '[', ']').lowercase()]

    inline fun <reified T> get(name: String): T = find(name) as? T ?: throw Problem("There is no $name here. Look it up again.")

    fun clear() = named.clear()

    companion object {
        private val MARK = Regex(" \\[[a-z]+ \\d+]")

        /** [text] without the names, which only an AI needs. */
        fun unmarked(text: String): String = text.replace(MARK, "")
    }
}
