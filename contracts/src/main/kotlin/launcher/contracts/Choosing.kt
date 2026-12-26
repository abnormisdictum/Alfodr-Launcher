package launcher.contracts

/** One thing to choose from: what the launcher knows it by, and what the person does. */
data class Option(val id: String, val label: String)

/** What a choice comes to. */
sealed interface Pick {
    data class One(val option: Option) : Pick

    /** Only the person can tell which of [among] it is. */
    data class Ask(val among: List<Option>) : Pick

    /** What was said fits nothing. */
    data object NotThere : Pick
}

/** The person's answer to a question with choices; [always] when it holds from now on. */
data class Choice(val index: Int, val always: Boolean = false)

/** An answer that holds from now on: for the question [key], which is [about] something, the option [id] called [label]. */
data class Habit(val key: String, val about: String, val id: String, val label: String)
