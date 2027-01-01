package launcher.phonetools

import java.time.LocalDate
import java.time.LocalTime
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.App
import launcher.contracts.Domain
import launcher.contracts.Person
import launcher.contracts.Problem
import launcher.contracts.Shortcut
import launcher.contracts.Tool

/**
 * One tool, and how the values that an AI gives it become an action. It belongs to a [domain], but isn't [listed]
 * there when that has better ones for the same. A [basic] tool is one that a model gets without searching. [needs] is the access without
 * which it can't work, as some editions are built without it.
 */
internal class Offer(val tool: Tool, val domain: Domain, val basic: Boolean = false, val listed: Boolean = true, val needs: Access? = null, val action: Wish.() -> Action.OnPhone)

/** What an AI asked for: its [values], read against the apps on this phone and today's date. What is wrong with them is told in a [Problem]. */
internal class Wish(private val values: Map<String, String>, val apps: List<App>, private val shortcuts: List<Shortcut>, val today: LocalDate) {
    fun maybe(name: String): String = values[name]?.trim().orEmpty()

    fun need(name: String): String = maybe(name).ifEmpty { throw Problem("$name is missing.") }

    fun yes(name: String): Boolean = maybe(name).lowercase() in setOf("yes", "true", "on")

    fun number(name: String, range: IntRange): Int =
        need(name).trimEnd('%').toDoubleOrNull()?.toInt()?.takeIf { it in range } ?: throw Problem("$name must be a number from ${range.first} to ${range.last}.")

    fun person() = Person(need("person"))

    fun app(name: String): App = bestNamed(name, apps, App::label) ?: throw Problem("There is no app called $name on this phone.")

    fun shortcut(id: String): Shortcut = shortcuts.find { idOf(it) == id } ?: throw Problem("There is no app action $id. Use find_app_actions first.")

    /** The language to send in, or nothing when that is English anyway. */
    fun language(): String = maybe("language").takeUnless { it.equals("English", ignoreCase = true) }.orEmpty()

    /** Seconds. A bare number is in seconds. */
    fun length(): Int = need("length").let { seconds(it) ?: it.toIntOrNull() }?.takeIf { it in 1..86_400 } ?: throw Problem("length must look like 12 minutes.")

    fun time(name: String = "time"): LocalTime = timeOfDay(need(name))?.let { (hour, minute) -> LocalTime.of(hour, minute) } ?: throw Problem("$name must look like 3:30 pm or 07:30.")

    /** One of the entries of [T], named as in a list of tools: in small letters. */
    inline fun <reified T : Enum<T>> oneOf(name: String, usual: T? = null): T =
        if (usual != null && maybe(name).isEmpty()) usual
        else enumValues<T>().find { it.name.lowercase() == need(name).lowercase().replace(' ', '_') } ?: throw Problem("$name must be one of ${listed<T>()}.")
}

/** The entries of [T] as an AI may name them. */
internal inline fun <reified T : Enum<T>> listed(): String = enumValues<T>().joinToString { it.name.lowercase() }
