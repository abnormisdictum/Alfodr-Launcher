package launcher.contacts

import java.text.Normalizer
import launcher.contracts.Alike
import launcher.contracts.ContactForm
import launcher.contracts.Person

/** The people in [all] that [said] can mean, only the closest kind of match: the exact name before a part of it, before one that sounds alike. */
internal fun matching(said: String, all: List<Person>): List<Person> {
    val wanted = simple(said)
    if (wanted.isEmpty()) return emptyList()
    val ranked = all.map { it to rank(wanted, simple(it.name)) }.filter { it.second != null }
    val best = ranked.minOfOrNull { it.second!! } ?: return emptyList()
    return ranked.filter { it.second == best }.map { it.first }
}

/** Those among [rows] who may be the person in [form]: "Sam Frostberg Office" may be "Sam Frostberg". Who shares a number or an address comes first. */
internal fun alike(form: ContactForm, rows: List<Person>): List<Alike> = rows.groupBy(Person::name).mapNotNull { (name, own) ->
    val shared = own.find { sameReach(it.number, form.number) || sameReach(it.number, form.email) }?.number.orEmpty()
    if (shared.isNotEmpty() || similar(name, form.name)) Alike(name, shared) else null
}.sortedByDescending { it.has.isNotEmpty() }

/** Whether two numbers or email addresses are the same. */
private fun sameReach(one: String, other: String) = other.isNotEmpty() && if ('@' in other) one.equals(other, ignoreCase = true) else '@' !in one && endOf(one) == endOf(other)

/** Whether all words of one name are in the other too, or both sound the same. */
private fun similar(one: String, other: String): Boolean {
    val (first, second) = simple(one) to simple(other)
    if (first.isEmpty() || second.isEmpty()) return false
    val (words, others) = first.split(' ').toSet() to second.split(' ').toSet()
    return words.containsAll(others) || others.containsAll(words) || sound(first) == sound(second)
}

/** The end of [number]: the same one may be written with or without its country code. */
internal fun endOf(number: String): String = number.filter(Char::isDigit).takeLast(COMPARED)

internal const val COMPARED = 9

private fun rank(wanted: String, name: String): Int? {
    val parts = name.split(' ')
    return when {
        name == wanted -> 0
        " $wanted " in " $name " -> 1
        parts.any { it.startsWith(wanted) } && wanted.length >= 3 -> 2
        sound(wanted) == sound(name) || parts.any { sound(it) == sound(wanted) } -> 3
        else -> null
    }
}

/** Lower case, without accents and punctuation: "Lucía Marín" becomes "lucia marin". */
internal fun simple(name: String): String = Normalizer.normalize(name.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

/** How a name sounds, roughly: "Catherine" and "Kathryn" are the same, "Sam" and "Tom" are not. */
internal fun sound(name: String): String {
    val same = SOUNDS.fold(name) { text, (written, spoken) -> text.replace(written, spoken) }
    return same.take(1) + same.drop(1).replace(Regex("[aeiouyhw ]"), "").replace(Regex("(.)\\1+"), "$1")
}

private val SOUNDS = listOf("ph" to "f", "ck" to "k", "gh" to "g", "th" to "t", "sch" to "s", "sh" to "s", "c" to "k", "q" to "k", "z" to "s", "j" to "g", "x" to "ks", "v" to "f")
