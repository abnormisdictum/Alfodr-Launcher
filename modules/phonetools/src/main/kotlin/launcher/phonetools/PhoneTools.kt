package launcher.phonetools

import java.time.LocalDate
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.App
import launcher.contracts.AppAnswer
import launcher.contracts.AppKind
import launcher.contracts.AppQuestion
import launcher.contracts.AppReply
import launcher.contracts.Hands
import launcher.contracts.Link
import launcher.contracts.Meant
import launcher.contracts.PhoneTool
import launcher.contracts.Problem
import launcher.contracts.Said
import launcher.contracts.Shortcut
import launcher.contracts.Verdict
import launcher.contracts.Wanted

/**
 * The tools for this phone that come from no other app. It answers as those apps do: "Access denied" for what is switched [off], and a
 * question first where something needs the person's yes. The work itself is done by [Hands], which it is given each time.
 */
class PhoneTools(private val apps: () -> List<App>, private val shortcuts: () -> List<Shortcut> = { emptyList() }, private val off: () -> Set<Access> = { emptySet() }, today: () -> LocalDate = LocalDate::now, now: () -> Long = System::currentTimeMillis) {
    private val offers = Offers(apps, shortcuts, today)
    private val commands = Commands(apps, today)
    private val codes = Codes(now)

    /** All tools, also those that are switched off. */
    fun all(): List<PhoneTool> = offers.all(off())

    /** The action that a fixed phrase asks for, or null when what was said in it makes no sense for that. */
    fun command(meant: Meant): Action? = commands.read(meant)

    /** Has the tool called [name] do its work with these [values], or ask first. The switch counts before all else, then the lock. */
    suspend fun open(name: String, values: Map<String, String>, wanted: Wanted, hands: Hands): AppReply {
        offers.needs(name)?.takeIf { it in off() }?.let { return denied(it) }
        if (hands.locked) throw Problem(Rules.LOCKED)
        return open(offers.action(name, values), wanted, hands)
    }

    /** As above, for an [action] that is known already, such as that of a fixed phrase. */
    suspend fun open(action: Action.OnPhone, wanted: Wanted, hands: Hands): AppReply = try {
        // Before anything is read or asked: a locked phone may be in anyone's hands.
        check(action, wanted, hands)
        val whole = hands.complete(action, wanted.aloud)
        if (check(whole, wanted, hands) == Verdict.Ask) asked(whole, wanted) else done(whole, wanted, hands)
    } catch (wrong: Problem) {
        denied(wrong, wanted)
    }

    /** Goes on after the person's answer to the question with this [code]. Only a yes has it done. */
    suspend fun answer(code: String, said: Said, hands: Hands): AppAnswer {
        val waiting = codes.take(code) ?: return AppAnswer("That question is over, so nothing was done.", refused = true)
        return when (said) {
            Said.YES, Said.STANDING -> agreed(waiting.action, waiting.wanted, hands)
            Said.NO -> AppAnswer("OK, I won't.", refused = true)
            Said.NOTHING -> AppAnswer("Nobody answered the question, so nothing was done.", refused = true)
        }
    }

    /** The phone may be locked again since the question. */
    private suspend fun agreed(action: Action.OnPhone, wanted: Wanted, hands: Hands): AppAnswer = try {
        check(action, wanted, hands)
        done(action, wanted, hands)
    } catch (wrong: Problem) {
        denied(wrong, wanted)
    }

    private fun check(action: Action.OnPhone, wanted: Wanted, hands: Hands): Verdict = Rules.check(action, hands.locked, wanted.words).also { if (it is Verdict.No) throw Problem(it.why) }

    private fun asked(action: Action.OnPhone, wanted: Wanted) = question(action).let { AppQuestion(codes.new(action, wanted), it.title, it, spoken(action), targetOf(action)) }

    private suspend fun done(action: Action.OnPhone, wanted: Wanted, hands: Hands) = hands.act(action, wanted.aloud).let { AppAnswer(it.text, files = it.pictures, words = Rules.wordsOf(action)) }

    /** Some access only turns out to be missing on the way. An AI is told so in the same words as above, and the person in their own. */
    private fun denied(wrong: Problem, wanted: Wanted): AppAnswer = denied(wrong.denied?.takeIf { wanted.byAI } ?: throw wrong)

    private fun denied(access: Access) = AppAnswer("Access denied. The user has switched off “${access.label}” in the launcher. Do not try again or look for another way. Tell the user, who can switch it on in Settings, Phone access.", refused = true)

    /** The link that makes another app do [action], or null when no link does. */
    fun link(action: Action.OnPhone): Link? = linkFor(action, apps())

    /** The link that every app for [kind] opens. */
    fun sample(kind: AppKind): Link = sampleOf(kind)

    /** The app actions that fit [words] best, one per line with the id to run it by. */
    fun find(words: String): String {
        val wanted = plain(words).split(' ').toSet()
        val fitting = shortcuts().map { it to fit(it, wanted) }.filter { it.second > 0 }.sortedByDescending { it.second }.take(MOST_FOUND)
        return if (fitting.isEmpty()) "No app action fits. You can still open an app." else fitting.joinToString("\n") { (shortcut, _) -> "${idOf(shortcut)}: ${shortcut.label} (${shortcut.app.label})" }
    }

    /** The installed apps with [words] in their name. */
    fun findApp(words: String): String {
        val wanted = plain(words)
        return apps().map(App::label).filter { wanted in plain(it) }.distinct().take(MOST_FOUND).joinToString("\n").ifEmpty { "No installed app has that in its name." }
    }

    /** How many of the [wanted] words are in the shortcut's name or its app's. */
    private fun fit(shortcut: Shortcut, wanted: Set<String>) = plain(shortcut.label + " " + shortcut.app.label).split(' ').toSet().count { it in wanted }

    private companion object {
        const val MOST_FOUND = 12
    }
}
