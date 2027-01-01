package launcher.app

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import launcher.contracts.Action
import launcher.contracts.Agent
import launcher.contracts.Asks
import launcher.contracts.Chat
import launcher.contracts.Choices
import launcher.contracts.Domain
import launcher.contracts.END_CONVERSATION
import launcher.contracts.KNOWLEDGE
import launcher.contracts.Line
import launcher.contracts.Message
import launcher.contracts.Mind
import launcher.contracts.Problem
import launcher.contracts.Role
import launcher.contracts.Thought
import launcher.contracts.ToolCall
import launcher.contracts.Use
import launcher.contracts.Whose
import launcher.contracts.agent
import launcher.contracts.offFor
import launcher.contracts.standIn

/** One request, from the words to the answer: what fits a fixed phrase is done at once, anything else goes to the AI with the tools of this phone. */
class Turn(private val modules: Modules, private val phone: Phone, private val doer: Doer, private val upkeep: Upkeep, private val phrases: PhraseKeeper, private val memories: MemoryKeeper, private val documents: KnowledgeKeeper) {
    private var chat: Chat? = null

    /** Who answers: the agent that the person chose, or the one that steps in for it. */
    private var answering = Agent("")

    /** Whether the person wished to end the conversation in the latest request. */
    var over = false
        private set

    /** Whether the answer stays off the screen until [reveal], because a voice is going to read it. */
    @Volatile private var held = false

    /** Whose words the chat has taken in so far: after those of others, more needs a yes. */
    private var takenIn = Whose.OWN

    /** The parts of the phone that a model on the server may read in this chat: each takes one yes. Null stands for the documents, which are no part of the phone. */
    private var shared = emptySet<Domain?>()

    /** The parts of the phone that the model asked for the tools of in this chat. */
    private var found = emptySet<Domain>()

    /** Who does each tool of the phone, as far as the AI knows in this chat: the door of an app, or none for what is off. Null before it asked for anything. */
    private var known: Map<String, String?>? = null

    /** What the person changed about those tools, behind the words that they said after it. */
    private var changes = emptyMap<Line, String>()

    /** What was refused in this answer: asking for the same again leads nowhere. */
    private val refused = mutableMapOf<Pair<String, Map<String, String>>, Outcome>()

    /** The parts of the phone that the AI opened in this answer: a second time gives it nothing new. */
    private val opened = mutableSetOf<Domain>()

    /** What the latest tool that worked said in this answer. Some models say nothing after it, and then this is the answer. */
    private var worked = ""

    /** What the AI thinks about this request; null when the person doesn't want to see that. */
    private var thinking: Thinking? = null

    /** Shows the conversation going on, or none after ten quiet minutes and with another agent. */
    fun show() {
        val with = chosen().talker
        val now = modules.chats.use { it.current(System.currentTimeMillis(), with) }
        if (chat?.with != with || chat?.lines?.isNotEmpty() == true) keep(now)
    }

    fun startAnew() = keep(newChat())

    private fun newChat() = chosen().talker.let { with -> modules.chats.use { it.new(with) } }

    private fun chosen() = modules.settings.use { it.read() }.agent

    /** Shows all of the conversation, also an answer that was held back until its voice began. */
    fun reveal() {
        held = false
        modules.communication.use { talk -> talk.show { it.copy(lines = chat?.lines.orEmpty(), writing = "", thinking = emptyList()) } }
    }

    /** Answers [words]; [aloud] when they were spoken. A [held] answer is saved, but doesn't show before [reveal]. */
    suspend fun answer(words: String, aloud: Boolean, held: Boolean = false): String {
        show()
        val action = phrases.understand(words)
        val command = action != null
        over = action == Action.EndConversation
        modules.detail(if (action != null) "A simple command: ${action.javaClass.simpleName}" else "A request for the AI")
        add(mine = true, words, command)
        this.held = held
        thinking = if (chosen().showThinking) Thinking(::showThoughts) else null
        val answer = if (action != null) Shelf.unmarked(perform(action, aloud, Whose.OWN).text) else think(aloud)
        add(mine = false, answer, command, thinking)
        return answer
    }

    /** Does [action] and answers with what came of it, for a request that didn't come from the voice line. [aloud] when the person is talking, and [held] as above. */
    suspend fun answer(words: String, action: Action, aloud: Boolean = false, held: Boolean = false): String {
        show()
        add(mine = true, words)
        this.held = held
        return Shelf.unmarked(perform(action, aloud, takenIn).text).also { add(mine = false, it) }
    }

    /** [words] is whose words are behind [action]. */
    private suspend fun perform(action: Action, aloud: Boolean, words: Whose): Outcome = doer.perform(action, aloud, words).also { takenIn = maxOf(takenIn, it.words) }

    /** Whether an earlier yes in this chat covers what was read [about] a part of the phone. */
    private fun mayHave(about: Domain?, asks: Asks) = when (asks) {
        Asks.EVERY_TIME -> false
        Asks.ONCE_PER_PART -> about in shared
        Asks.ONCE_PER_CHAT -> shared.isNotEmpty()
    }

    /** Other apps are asked for their tools whenever the AI opens a part of the phone, as the person may have switched some on or off. And before a [call] is refused: an app may have been updated since. */
    private suspend fun actionOf(call: ToolCall): Action.Own {
        if (modules.lent == null) upkeep.borrowTools()
        val action = try {
            modules.catalogue.use { it.action(call) }
        } catch (_: Problem) {
            upkeep.borrowTools()
            modules.catalogue.use { it.action(call) }
        }
        if (action is Action.SearchTools) upkeep.borrowTools()
        return action
    }

    /** Tells the AI, with the person's latest words, what they switched on or off since it last heard of it. */
    private suspend fun tellChanges() {
        upkeep.renewTools()
        if (modules.lent == null) return
        val tools = modules.catalogue.use { it.onPhone(phone.offered, answering.off) }
        val now = tools.associate { one -> one.tool.name to one.door.takeIf { one.on } }
        val before = known.also { known = now } ?: return
        val (allowed, denied) = now.filter { (name, door) -> door != before[name] }.keys.partition { now[it] != null }
        if (allowed.isEmpty() && denied.isEmpty()) return
        found = found + tools.filter { it.tool.name in allowed }.map { it.domain }
        val told = listOf("The user changed the phone tools.", namesOf("Allowed now", allowed), namesOf("Denied now", denied)).filter(String::isNotEmpty).joinToString(" ")
        chat?.lines?.lastOrNull()?.let { changes = changes + (it to told) }
    }

    private fun namesOf(title: String, names: List<String>) = if (names.isEmpty()) "" else "$title: ${names.joinToString()}."

    /** Lets the AI answer, and does what it asks for in between, a few times at most. */
    private suspend fun think(aloud: Boolean): String {
        upkeep.needModel(Use.CHAT)
        answering = modules.settings.use { it.read() }.run { ready(agent) }
        tellChanges()
        refused.clear()
        opened.clear()
        worked = ""
        val steps = mutableListOf<Message>()
        var step = 0
        var fruitless = 0
        while (true) {
            step++
            // Without tools, all that is left is to answer: that ends every loop, and the person still hears what came of it.
            val last = fruitless >= MOST_FRUITLESS || step == MOST_STEPS
            if (last) {
                modules.detail("No more tools for this answer, at step $step")
                steps += Message(Role.USER, ANSWER_NOW)
            }
            val reply = modules.router.use { router -> router.ask(Use.CHAT) { mind -> modules.detail("Thinking on the ${if (mind.onPhone) "phone" else "server"}"); answering = agentOn(mind); showWho(mind); mind.answer(prompt(mind) + steps, if (last) emptyList() else tools(mind, aloud), { thinking?.hears(it) }, ::showWriting) } }
            showWriting("")
            if (last || reply.calls.isEmpty()) return reply.text.ifBlank { Shelf.unmarked(worked) }.ifBlank { throw Problem("The AI gave no answer. Please try again.") }
            if (reply.calls.all { it.tool == END_CONVERSATION }) return goodbye(reply.text)
            steps += reply
            val results = reply.calls.map { call -> result(call, aloud).also { steps += Message(Role.TOOL, told(call, it), answers = call.id) } }
            if (results.all { it.failed }) fruitless++
            val pictures = results.flatMap { it.pictures }
            if (pictures.isNotEmpty()) steps += Message(Role.USER, PICTURES, pictures = pictures)
        }
    }

    /** On the phone, another agent may step in for the chosen one, with its own instructions and tools. */
    private fun agentOn(mind: Mind): Agent = modules.settings.use { it.read() }.run { ready(if (mind.onPhone && !agent.onPhone) standIn ?: agent else agent) }

    /** [agent] without what the person switched off for all. One on the phone only searches the documents here, so without any it needs no tool for that. */
    private fun Choices.ready(agent: Agent) = agent.copy(off = offFor(agent) + if (agent.onPhone && !documents.any()) setOf(KNOWLEDGE) else emptySet())

    /** What the AI is told came of its [call]. What goes wrong is told too, so that it can say so or try another way. */
    private suspend fun result(call: ToolCall, aloud: Boolean): Outcome = refused[call.tool to call.values]?.also { modules.detail("${call.tool} was refused already") } ?: try {
        modules.detail("The AI wants ${call.tool} with ${call.values.keys}")
        thinking?.does(stepOf(call))
        val action = withMore(actionOf(call))
        if (!mayUse(call, action)) return Outcome("Access denied. The user has not allowed you ${call.tool}${if (action is Action.SearchTools) " for this part of the phone" else ""}.", refused = true).also { refused[call.tool to call.values] = it }
        if (action is Action.SearchTools && !opened.add(action.domain)) return Outcome("You opened this part already. Call one of its tools now, or answer: ${namesIn(action.domain)}.", failed = true)
        val outcome = perform(action, aloud, maxOf(takenIn, Whose.AI))
        if (outcome.refused) refused[call.tool to call.values] = outcome
        val told = if (action is Action.SearchTools) Outcome(open(action.domain) + outcome.text) else outcome
        toldTo(call, told, aloud).also {
            modules.detail("${call.tool} gave ${it.text.length} letters")
            if (!it.failed && action !is Action.SearchTools) worked = it.text
        }
    } catch (wrong: Problem) {
        modules.detail("${call.tool} wasn't done: ${wrong.message}")
        toldTo(call, Outcome("Not done: ${wrong.message}", whoseWords(wrong), failed = true), aloud)
    }

    /** A refusal says first that nothing was done, and last what to do now: without that, some models answered that the mail was sent, or tried another app. */
    private fun told(call: ToolCall, outcome: Outcome) = if (outcome.refused) "Not done. ${outcome.text} Do not try again or look for another way. Tell the user that ${call.tool} was not done." else outcome.text

    /** Adds to [action] what the launcher knows and the AI isn't asked for. */
    private fun withMore(action: Action.Own): Action.Own = when (action) {
        is Action.Remember -> action.copy(asked = askedToRemember())
        is Action.SearchKnowledge -> action.copy(off = answering.off, small = answering.onPhone)
        else -> action
    }

    /** Whether the person's latest words say themselves that something should be remembered. */
    private fun askedToRemember() = chat?.lines?.lastOrNull { it.mine }?.let { ASKED.containsMatchIn(it.text) } == true

    /** An AI may ask for a tool that it was never given, so what the person switched off for the agent is denied here too. */
    private fun mayUse(call: ToolCall, action: Action.Own): Boolean = if (action is Action.UseServerTool) action.tool.id in answering.outside else modules.catalogue.use { all ->
        all.sourceOf(call.tool) !in answering.off && (action !is Action.SearchTools || answering.off.isEmpty() || all.tools(action.domain, phone.offered, answering.off).isNotEmpty())
    }

    /** Gives the AI the tools for [domain] from now on, and tells it which: "Done" would sound as if the person's wish were. */
    private fun open(domain: Domain): String {
        found = found + domain
        return "Nothing is done yet. You can call these now: ${namesIn(domain)}.\n"
    }

    private fun namesIn(domain: Domain) = modules.catalogue.use { it.tools(domain, phone.offered, answering.off) }.joinToString { it.name }

    /** What the model gets of [outcome], which came of its [call]: private words and pictures go to the server only after a yes. Apps that ask the person themselves have seen to that. */
    private suspend fun toldTo(call: ToolCall, outcome: Outcome, aloud: Boolean): Outcome {
        val about = modules.catalogue.use { it.domainOf(call) }
        val asks = modules.settings.use { it.read() }.asks
        if (outcome.words != Whose.PRIVATE || outcome.settled || upkeep.thinksHere() || mayHave(about, asks)) return outcome
        if (!doer.perform(Action.TellModel(outcome.text, about, asks, outcome.pictures), aloud, Whose.PRIVATE).agreed) return Outcome("The user doesn't want you to know this.", failed = true)
        shared = shared + about
        return outcome
    }

    private fun whoseWords(wrong: Problem) = if (wrong.secret) Whose.PRIVATE else Whose.OWN

    /** The small models on the phone choose worse the more tools they have, so they don't get the one for the end. */
    private fun tools(mind: Mind, aloud: Boolean) = modules.catalogue.use { it.tools(small = mind.onPhone, phone.offered, found, answering.off) + it.outsideTools(answering.outside) + if (goesOn(aloud) && !mind.onPhone) listOf(it.endingTool()) else emptyList() }

    /** Whether the launcher listens again after this answer. */
    private fun goesOn(aloud: Boolean) = aloud && modules.settings.use { it.read() }.keepListening

    /** The AI's last [words] in a conversation that it ends for the person. */
    private fun goodbye(words: String): String {
        modules.detail("The AI ends the conversation")
        over = true
        return words.ifBlank { "Goodbye." }
    }

    /** What the launcher answered by itself may hold private words, so the server doesn't get it. The phone's engine reads slowly, so it gets less. The time comes last there: it keeps in mind all that is the same as before, and only that. */
    private fun prompt(mind: Mind): List<Message> {
        if (!mind.onPhone) return listOf(Message(Role.SYSTEM, modules.briefing.use { it.whole(answering, atOnce(), toFind(), hasOutside(), memories.knownTo(answering, Int.MAX_VALUE), now()) })) + history(MOST_LINES).map { if (it.command && !it.mine) it.copy(text = BY_ITSELF) else it }.map(::messageOf)
        val lines = history(FEW_LINES).map(::messageOf)
        return listOf(Message(Role.SYSTEM, modules.briefing.use { it.short(answering, hasOutside(), memories.knownTo(answering, FEW_LETTERS)) })) + lines.dropLast(1) + lines.takeLast(1).map { it.copy(text = "${it.text}\n(It is ${now()}.)") }
    }

    private fun showWho(mind: Mind) { if (mind.onPhone) modules.communication.use { talk -> talk.show { it.copy(doing = "Thinking on this phone") } } }

    private fun now(): String = LocalDateTime.now().format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.FULL, FormatStyle.SHORT))

    private fun history(most: Int) = chat?.lines.orEmpty().takeLast(most)

    private fun messageOf(line: Line) = Message(if (line.mine) Role.USER else Role.ASSISTANT, line.text + changes[line]?.let { "\n($it)" }.orEmpty())

    /** The names of the tools that an agent on the server has from the start. What it found since isn't among them, so its instructions stay the same and the server needn't read them again. */
    private fun atOnce(): Set<String> = modules.catalogue.use { it.tools(small = false, phone.offered, off = answering.off) }.map { it.name }.toSet()

    /** The names of all tools that it may use on this phone. */
    private fun toFind(): Set<String> = modules.catalogue.use { it.onPhone(phone.offered, answering.off) }.filter { it.on }.map { it.tool.name }.toSet()

    private fun hasOutside() = modules.catalogue.use { it.outsideTools(answering.outside) }.isNotEmpty()

    private fun showWriting(words: String) = if (held) Unit else modules.communication.use { talk -> talk.show { it.copy(writing = words) } }

    private fun showThoughts(thoughts: List<Thought>) = modules.communication.use { talk -> talk.show { it.copy(thinking = thoughts) } }

    private fun stepOf(call: ToolCall) = Thought(call.values.values.joinToString(), call.tool)

    private fun add(mine: Boolean, text: String, command: Boolean = false, thinking: Thinking? = null) {
        val line = Line(mine, text, System.currentTimeMillis(), command, thinking?.thoughts.orEmpty(), thinking?.ms ?: 0)
        keep(modules.chats.use { chats -> chats.add(chat ?: newChat(), line) })
    }

    private fun keep(now: Chat) {
        if (now.id != chat?.id) { takenIn = Whose.OWN; shared = emptySet(); found = emptySet(); known = null; changes = emptyMap(); doer.forget() }
        chat = now
        if (!held) reveal()
    }

    private companion object {
        const val MOST_STEPS = 12
        const val MOST_LINES = 20
        const val FEW_LINES = 5
        const val FEW_LETTERS = 1_200
        val ASKED = Regex("""(?i)\bremember|\bmemori[sz]e|\bdon['’]?t forget|\bkeep in mind|\bnote (that|down)|\bmake a note""")
        const val PICTURES = "(The pictures that your tool got.)"
        const val BY_ITSELF = "(The launcher answered this by itself.)"

        /** After so many rounds in which nothing worked, more of them would only be a loop. */
        const val MOST_FRUITLESS = 3
        const val ANSWER_NOW = "(You can't use tools any more. Tell me in one or two sentences what was done and what wasn't.)"
    }
}
