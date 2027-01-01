package launcher.app

import java.util.UUID
import launcher.communication.doing
import launcher.communication.question
import launcher.contracts.Action
import launcher.contracts.AppAnswer
import launcher.contracts.AppReply
import launcher.contracts.AppTool
import launcher.contracts.Attachment
import launcher.contracts.Domain
import launcher.contracts.Learns
import launcher.contracts.Passage
import launcher.contracts.Problem
import launcher.contracts.Said
import launcher.contracts.Verdict
import launcher.contracts.Wanted
import launcher.contracts.Whose
import launcher.contracts.isOwn

/**
 * What came of an action, in words. [words] is whose words are in it; [agreed] is false when the person said no. [pictures] show what [text] is about.
 * [settled] when another app has seen to it itself that the AI may have this, and [refused] when asking for the same again leads nowhere. All that is refused has [failed], and so has what was asked for wrongly.
 */
class Outcome(val text: String, val words: Whose = Whose.OWN, val agreed: Boolean = true, val pictures: List<Attachment> = emptyList(), val settled: Boolean = false, val refused: Boolean = false, val failed: Boolean = refused)

/**
 * Passes each wish on to who does it: the launcher's own phone tools, another app or a tool server. Those decide what may be done and what needs a
 * yes, and the launcher only takes their questions to the person. What nobody else does, such as remembering, it does itself.
 */
class Doer(private val modules: Modules, private val phone: Phone, private val consent: Consent, private val upkeep: Upkeep, private val memories: MemoryKeeper, private val documents: KnowledgeKeeper) {
    private val shelf = Shelf()
    private val reading = Reading(modules, phone, shelf, upkeep)
    private val translating = Translating(modules, upkeep)
    private val completer = Completer(modules, phone, Decider(modules, consent, upkeep), reading, upkeep, shelf, translating)
    private val hands = PhoneHands(modules, phone, completer, reading, upkeep)

    /** Tells the apps that ask the person themselves which chat it is, and nothing else about it. */
    private var mark = newMark()

    /** [aloud] when the person is talking rather than typing; [words] is whose words are behind the wish. */
    suspend fun perform(wish: Action, aloud: Boolean, words: Whose): Outcome = safely(modules) {
        when {
            wish is Action.OnPhone -> onPhone(wish.javaClass.simpleName, aloud) { modules.phoneTools.use { it.open(wish, Wanted(words, aloud, byAI = false), hands) } }
            wish is Action.UseAppTool && wish.tool.isOwn -> onPhone(wish.tool.tool.name, aloud) { modules.phoneTools.use { it.open(wish.tool.tool.name, wish.values, Wanted(words, aloud, byAI = true), hands) } }
            wish is Action.UseAppTool && wish.tool.asks -> inApp(wish, aloud)
            else -> byItself(wish as Action.Own, aloud, words)
        }
    }

    /** The phone tools begin with [open], and may have a question first. */
    private suspend fun onPhone(what: String, aloud: Boolean, open: suspend () -> AppReply): Outcome {
        val answer = passedOn("The launcher", what, aloud, open) { code, said -> modules.phoneTools.use { it.answer(code, said, hands) } }
        return Outcome(answer.text, answer.words ?: Whose.OWN, pictures = answer.files, refused = answer.refused)
    }

    /** The app decides whether [wish] may be done and what needs a yes. */
    private suspend fun inApp(wish: Action.UseAppTool, aloud: Boolean): Outcome {
        val (tool, values) = wish
        val chat = mark
        val answer = passedOn(tool.app.label, tool.tool.name, aloud, { modules.appTools.useAside { it.open(tool, values, chat) } }) { code, said -> modules.appTools.useAside { it.answer(tool, values, chat, code, said) } }
        return Outcome(inWords(tool, answer), modules.security.use { it.wordsOf(wish) }, pictures = answer.files.filter { it.type.startsWith(PICTURE) }, settled = true, refused = answer.refused)
    }

    /** Takes the question of [who] about [what] to the person, if there is one, and their answer back. */
    private suspend fun passedOn(who: String, what: String, aloud: Boolean, open: suspend () -> AppReply, answer: suspend (String, Said) -> AppAnswer): AppAnswer = AppAsking(
        open = open,
        ask = { asked -> consent.agrees(asked.card ?: question(who, asked.text), asked.aloud, aloud && !tapOnly()) },
        answer = { asked, said -> answer(asked.code, said) },
        note = { modules.note("$who asked about $what, $it") },
    ).run()

    /** Does [wish] as the launcher's own work, after a yes if it needs one. */
    private suspend fun byItself(wish: Action.Own, aloud: Boolean, words: Whose): Outcome {
        // Before anything is read or asked: a locked phone may be in anyone's hands.
        check(wish, words)
        val action = complete(wish)
        if (check(action, words) == Verdict.Ask && !consent.agrees(action, aloud && !tapOnly())) return Outcome("OK, I won't.", agreed = false, refused = true)
        if (action is Action.UseServerTool) return sentOut(action)
        return Outcome(act(action), modules.security.use { it.wordsOf(action) })
    }

    private fun check(action: Action.Own, words: Whose): Verdict = modules.security.use { it.check(action, phone.isLocked, words) }.also { if (it is Verdict.No) throw Problem(it.why) }

    /** Fills in what [action] leaves open, so that a yes is to exactly that. */
    private suspend fun complete(action: Action.Own): Action.Own = when (action) {
        is Action.Remember -> remembered(action)
        is Action.UseServerTool -> action.copy(tool = modules.toolServers.use { it.current(action.tool) })
        is Action.SearchKnowledge -> action.copy(found = documents.find(action))
        else -> action
    }

    /** The person chose whether an agent may keep something by itself. */
    private fun remembered(action: Action.Remember): Action.Remember {
        val learns = modules.settings.use { it.read() }.learns
        if (learns == Learns.WHEN_ASKED && !action.asked) throw Problem("The user wants you to remember only what they ask you to. Don't try again.")
        return action.copy(ask = learns == Learns.ASK)
    }

    /** Has a tool server do [action]. What comes back are the words of strangers. */
    private suspend fun sentOut(action: Action.UseServerTool): Outcome {
        modules.note("${action.tool.server.called} is asked for ${action.tool.name}")
        val answer = modules.toolServers.use { it.use(action.tool, action.values) }
        return Outcome(answer.text, modules.security.use { it.wordsOf(action) }, pictures = answer.files)
    }

    private fun tapOnly() = modules.settings.use { it.read() }.tapOnly

    /** Another chat begins, where nothing was read yet. */
    fun forget() {
        shelf.clear()
        mark = newMark()
    }

    private fun newMark() = UUID.randomUUID().toString()

    /** Does [action] and tells what came of it. */
    private suspend fun act(action: Action.Own): String {
        when (action) {
            is Action.UseTheme -> { upkeep.choose { it.copy(theme = action.theme) }; upkeep.shareTheme() }
            is Action.Remember -> memories.learn(action.note, action.asked)
            is Action.EndConversation -> Unit
            is Action.Translate -> return translating.translate(action.text, action.language)
            is Action.SearchKnowledge -> return found(action.found)
            is Action.TellModel -> return action.text
            is Action.UseAppTool -> return inWords(action.tool, modules.appTools.useAside { it.use(action.tool, action.values) })
            is Action.UseServerTool -> throw Problem("The launcher doesn't know which server to ask.")
            is Action.SearchTools -> return hands.choices(action.domain).joinToString("\n")
        }
        return doing(action)
    }

    /** What another app says, with the data behind it: an AI needs the ids in there for the next step. */
    private fun inWords(tool: AppTool, answer: AppAnswer): String {
        val whole = listOf(answer.text, answer.data.takeIf { it != "{}" }.orEmpty()).filter(String::isNotEmpty).joinToString("\n")
        return if (tool.domain == Domain.MESSAGES) modules.security.use { it.hideCodes(whole) } else whole
    }

    /** What the AI is told of the [passages]. Those from this phone show on the screen too. */
    private fun found(passages: List<Passage>): String {
        documents.showFound(passages)
        return if (passages.isEmpty()) "Nothing in Knowledge fits these words." else passages.joinToString("\n\n") { "From ${it.source}: ${it.text}" }
    }

    private companion object {
        const val PICTURE = "image/"
    }
}
