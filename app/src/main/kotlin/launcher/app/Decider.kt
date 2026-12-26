package launcher.app

import launcher.contracts.Habit
import launcher.contracts.Option
import launcher.contracts.Pick
import launcher.contracts.Problem

/** Settles which one is meant when there are several, and keeps the answers that are to hold from now on. */
class Decider(private val modules: Modules, private val consent: Consent, private val upkeep: Upkeep) {

    /**
     * One of [options]. The answer to [title] can be kept under [key], as a habit [about] something; without a key it can't.
     * [said] is the one that was asked for, and [usual] the id of the one that Android uses.
     */
    suspend fun one(title: String, key: String, about: String, options: List<Option>, aloud: Boolean, said: String = "", usual: String? = null): Option {
        val kept = modules.settings.use { it.read() }.habits.find { it.key == key }?.id
        return when (val pick = modules.chooser.use { it.pick(options, said, kept, usual) }) {
            is Pick.One -> pick.option
            is Pick.Ask -> ask(title, key, about, pick.among.take(MOST), aloud)
            Pick.NotThere -> throw Problem("There is no “$said” here. There is: ${options.joinToString { it.label }.ifEmpty { "nothing" }}.")
        }
    }

    private suspend fun ask(title: String, key: String, about: String, among: List<Option>, aloud: Boolean): Option {
        val choice = consent.choose(title, among.map(Option::label), aloud, canKeep = key.isNotEmpty()) ?: throw Problem("OK, I won't.")
        return among[choice.index].also { if (choice.always && key.isNotEmpty()) keep(Habit(key, about, it.id, it.label)) }
    }

    private fun keep(habit: Habit) = upkeep.choose { it.copy(habits = it.habits.filter { old -> old.key != habit.key } + habit) }

    private companion object {
        const val MOST = 5
    }
}
