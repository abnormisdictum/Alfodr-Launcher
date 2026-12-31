package launcher.app

import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import launcher.apptools.AppNews
import launcher.communication.question
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.App
import launcher.contracts.CallAnswer
import launcher.contracts.HeardAnswer
import launcher.contracts.Caller
import launcher.contracts.Choices
import launcher.contracts.Event
import launcher.contracts.News
import launcher.contracts.Page
import launcher.contracts.Person
import launcher.contracts.Problem
import launcher.contracts.SettingsPage
import launcher.contracts.Use
import launcher.contracts.View
import launcher.contracts.Wake
import launcher.contracts.agent

/**
 * The main app: it starts the modules, passes what the person does to the one that handles it, and
 * shows what goes wrong. It does nothing itself. Everything here runs one after the other, off the
 * screen's thread.
 */
class Orchestrator(private val modules: Modules, private val view: MutableStateFlow<View>, private val android: Phone) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1) + CoroutineExceptionHandler { _, fault -> unexpected(fault) })
    private val upkeep = Upkeep(modules)
    private val phone = SwitchedPhone(android, { modules.settings.use { it.read() }.switches }, { access, on -> upkeep.choose { it.copy(switches = it.switches + (access to on)) } }, { modules.decidedElsewhere }) { access -> modules.communication.use { it.confirm(question(access)) } }
    private val keeper = ModelKeeper(modules, phone) { documents.read() }
    private val voice = Voice(modules, phone, scope, { upkeep.needModel(Use.HEAR) })
    private val widgets = WidgetKeeper(modules, phone, upkeep)
    private val background = BackgroundKeeper(modules, phone, upkeep)
    private val updates = UpdateKeeper(modules, upkeep, view)
    private val phrases = PhraseKeeper(modules, upkeep, view)
    private val agents = AgentKeeper(upkeep, view)
    private val memories = MemoryKeeper(modules, phone, upkeep, view) { run(it) }
    private val documents = KnowledgeKeeper(modules, phone, upkeep, view) { run(it) }
    private val servers = ServerKeeper(modules, upkeep, view)
    private val calls = CallKeeper(modules, phone, voice, view)
    private val consent = Consent(modules, voice)
    private val turn = Turn(modules, phone, Doer(modules, phone, consent, upkeep, memories, documents), upkeep, phrases, memories, documents)

    /** The request being answered. There is one at a time: a new one ends it. */
    private var request: Job? = null

    /** Whether the request came by voice. */
    @Volatile private var spoken = false

    /** When the last spoken request ended. An app that it opened covers the launcher only a moment later. */
    @Volatile private var spokenUntil = 0L

    /** Bringing a newer version of the launcher. */
    private var updating: Job? = null

    /** Keeping the launcher running while it downloads. */
    private var carrying: Job? = null

    /** Showing and hiding the bubble. */
    private var floating: Job? = null

    /** Telling the person who calls. */
    private var announcing: Job? = null

    /** Having other apps tell of their tools, and of calls as the person chose. */
    private var following: Job? = null

    /** Waiting for the wake word, whenever that may be. */
    private var waiting: Job? = null

    /** Starts every module that has work to do from the beginning. Each on its own: one that fails doesn't stop the others. */
    fun start() {
        run { upkeep.loadChoices(); keepSwitches(); if (!view.value.choices.setUp) go(Page.SETUP) }
        run { view.map(::state).distinctUntilChanged().collect(modules::detail) }
        run { modules.timers.use { it.restore(System.currentTimeMillis()) } }
        run { servers.show() }
        run { memories.show() }
        run { documents.show(); documents.read() }
        run { upkeep.scanApps() }
        run { modules.scanner.use { scanner -> scanner.watch { run { upkeep.scanApps() }; run { calls.follow() }; run { borrowTools() } } } }
        run { borrowTools() }
        run { if (view.value.choices.server != null) upkeep.checkServer() }
        run { modules.presence.use { presence -> presence.watch { inUse -> view.update { it.copy(awake = inUse) }; if (!inUse && request?.isActive != true) run { leaveBubble() } } } }
        floating?.cancel()
        floating = run { view.map(::floats).distinctUntilChanged().collect(::showBubble) }
        run { keeper.unfinished().forEach { offer -> run { keeper.fetch(offer) } } }
        carrying?.cancel()
        carrying = run { view.map { Carried(current(it), it.onScreen) }.distinctUntilChanged().collect { carry(it.download) } }
        following?.cancel()
        following = run { view.map { it.choices.sayWho }.distinctUntilChanged().collect { calls.follow() } }
        waiting?.cancel()
        waiting = run { view.map(::awaited).distinctUntilChanged().collectLatest { words -> while (words != null) waitFor(words) } }
    }

    /** The launcher came to the front. */
    fun shown() {
        run { view.update { it.copy(granted = phone.granted, offered = phone.offered, isHome = phone.isHome, isAssistant = isAssistant(), onScreen = true, bubble = false) } }
        run { calls.follow() }
        run { stay() }
        run { if (request?.isActive != true) turn.show() }
        run { upkeep.scanDaily() }
        run { upkeep.refresh() }
        run { memories.refresh() }
        run { documents.refresh() }
    }

    /** Another app says that something changed in it. */
    fun take(news: News) {
        run {
            modules.note("${news.app} has news: ${news.uri}")
            when (news.uri) {
                AppNews.RINGING -> rang(calls.caller(news))
                AppNews.OTHERS -> calls.follow()
                AppNews.TOOLS -> borrowTools()
            }
        }
    }

    /** Looks what other apps lend now. That can change what the launcher itself has switches for. */
    private suspend fun borrowTools() {
        upkeep.borrowTools()
        view.update { it.copy(offered = phone.offered) }
    }

    /** It rings for [caller], or for nobody any more. The same call may be told of twice. */
    private fun rang(caller: Caller?) {
        if (caller != null && caller.id == view.value.ringing?.caller?.id) return
        leaveCall()
        if (caller == null || !calls.maySpeak()) return
        warmUp()
        announcing = run { calls.announce(caller)?.let { answer -> run { answerCall(caller, answer) } } }
    }

    /** Does what the person said or tapped about [caller]. That was the yes for it. */
    private suspend fun answerCall(caller: Caller, heard: HeardAnswer) {
        leaveCall()
        calls.act(caller, heard.answer)
        if (heard.answer == CallAnswer.DECLINE_AND_WRITE) writeTo(caller, heard.message)
    }

    /** Sends [message] to [caller] after a yes, as any text. Asks for the words first when there are none yet. */
    private fun writeTo(caller: Caller, message: String) = ask {
        spoken = true
        if (!view.value.onScreen) view.update { it.copy(bubble = Access.BUBBLE in phone.granted) }
        try {
            val words = message.ifEmpty { wordsFor(caller) }
            voice.say(if (words == null) "I didn't hear a message, so I sent nothing." else turn.answer(words, Action.SendText(Person(caller.name), words), aloud = true, held = true), turn::reveal)
        } finally {
            turn.reveal()
            spokenUntil = SystemClock.elapsedRealtime()
            leaveBubble()
        }
    }

    private suspend fun wordsFor(caller: Caller): String? = voice.talk("Declined. What shall I tell ${caller.name}?")

    /** Says and shows nothing more about the call. */
    private fun leaveCall() {
        announcing?.cancel()
        view.update { it.copy(ringing = null) }
    }

    /** Whether the assistant is over another app, [now] that there is a conversation or a call. */
    private fun floats(now: View) = now.bubble || now.ringing != null && !now.onScreen && Access.BUBBLE in now.granted

    private fun isAssistant() = modules.assistant.use { it.chosen }

    /** Looks for a newer version of this app, if it is time to. */
    fun lookForUpdate() { run { updates.lookWhenDue() } }

    /** Another app, or nothing, is on the screen now. A conversation goes on there: Android lets that begin only at this moment, so it can't wait for its turn. */
    fun hidden() {
        view.update { it.copy(onScreen = false) }
        modules.detail("Left the screen, in a conversation: ${conversing()}")
        if (!conversing()) return
        try {
            modules.presence.use { it.stay(waits = view.value.choices.wake == Wake.ALWAYS) }
        } catch (problem: Problem) {
            notice(problem.message)
        }
        run {
            // Other apps cover the launcher for a blink when it asks them for something.
            delay(BLINK_MS)
            if (view.value.onScreen) return@run
            view.update { it.copy(bubble = Access.BUBBLE in phone.granted) }
            while (request?.isActive == true) request?.join()
            stay()
        }
    }

    private fun conversing() = spoken && Access.MICROPHONE in phone.granted && (request?.isActive == true || SystemClock.elapsedRealtime() - spokenUntil < MOMENT_MS)

    /** The person selected [text] in another app and chose Translate. */
    fun translate(text: String) = ask { turn.answer(text, Action.Translate(text, "English")) }

    fun on(event: Event) {
        modules.detail("The person: ${event.javaClass.simpleName}")
        when (event) {
            is Event.Ask -> run { typed(event.words) }
            Event.Speak -> run { speak() }
            Event.DoneSpeaking -> voice.finish()
            Event.Stop -> run { stop() }
            is Event.Answer -> run { modules.communication.use { it.answer(event.yes) } }
            is Event.Pick -> run { modules.communication.use { it.pick(event.choice) } }
            is Event.Go -> run { go(event.page) }
            is Event.AnswerRing -> run { view.value.ringing?.let { answerCall(it.caller, HeardAnswer(event.answer)) } }
            is Event.Announce -> run { upkeep.choose { it.copy(sayWho = event.who) } }
            Event.NewChat -> run { request?.cancelAndJoin(); view.update { it.copy(learned = null, found = emptyList()) }; turn.startAnew() }
            Event.ReadNotice -> notice("")
            Event.CloseBubble -> run { stop(); leaveCall(); leaveBubble() }
            Event.ComeBack -> run { phone.show() }
            is Event.Open -> run { open(event.app) }
            is Event.LongPress -> run { upkeep.menu(event.app) }
            Event.CloseMenu -> closeMenu()
            is Event.OpenShortcut -> run { closeMenu(); modules.links.use { it.open(event.shortcut) } }
            is Event.Pin -> run { closeMenu(); pin(event.app, event.on) }
            is Event.AboutApp -> run { closeMenu(); modules.links.use { it.about(event.app) } }
            is Event.AddWidget -> run { if (widgets.add(event.offer)) go(Page.HOME) }
            is Event.RemoveWidget -> run { widgets.remove(event.widget) }
            Event.PickBackground -> run { notice(""); if (background.pick()) go(Page.HOME) }
            Event.DropBackground -> run { background.drop() }
            is Event.Connect -> run { if (Build.VERSION.SDK_INT >= 37) phone.allow(Access.HOME_NETWORK); upkeep.connect(event.server) }
            is Event.Choose -> run { choose(event.choices) }
            Event.TryVoice -> run { notice(""); voice.say("Hello. This is how I sound.") }
            is Event.ChooseAgent -> run { meet { agents.choose(event.agent) } }
            is Event.OpenAgent -> run { agents.open(event.agent); go(Page.AGENT) }
            is Event.KeepAgent -> run { meet { agents.keep(event.agent) } }
            is Event.DropAgent -> run { meet { agents.drop(event.agent) }; go(Page.AGENTS) }
            is Event.OpenToolServer -> run { servers.open(event.server); go(if (event.server == null) Page.EDIT_SERVER else Page.TOOL_SERVER) }
            is Event.ReachToolServer -> run { notice(""); servers.reach(event.server); if (view.value.page == Page.EDIT_SERVER) go(Page.TOOL_SERVER) }
            is Event.KeepToolServer -> run { servers.keep(event.server) }
            is Event.DropToolServer -> run { servers.drop(event.server); go(Page.TOOL_SERVERS) }
            is Event.OpenNote -> run { memories.open(event.note); go(Page.NOTE) }
            is Event.KeepNote -> run { memories.keep(event.note); go(Page.MEMORY) }
            is Event.DropNote -> run { memories.forget(event.note); if (view.value.page == Page.NOTE) go(Page.MEMORY) }
            is Event.SyncMemory -> run { notice(""); memories.share(event.on) }
            Event.ExportMemory -> run { notice(if (memories.export()) "Your file is written." else "") }
            Event.ClearMemory -> run { notice(""); memories.clear() }
            is Event.NewCollection -> run { documents.collect(event.name); go(Page.COLLECTION) }
            is Event.OpenCollection -> run { documents.open(event.collection); go(Page.COLLECTION) }
            is Event.RenameCollection -> run { notice(""); documents.rename(event.collection, event.name) }
            is Event.DropCollection -> run { documents.drop(event.collection); go(Page.KNOWLEDGE) }
            is Event.ShowDocument -> run { documents.open(event.id); go(Page.DOCUMENT) }
            is Event.KeepDocument -> run { documents.change(event.document, event.text); go(Page.COLLECTION) }
            is Event.DropDocument -> run { documents.drop(event.document); go(Page.COLLECTION) }
            is Event.AddFile -> run { notice(""); if (documents.addFile(event.document)) go(Page.COLLECTION) }
            is Event.AddPage -> run { notice(""); documents.addPage(event.address, event.collection); go(Page.COLLECTION) }
            is Event.FetchAgain -> run { notice(""); documents.fetchAgain(event.document); go(Page.COLLECTION) }
            is Event.FindMeaning -> run { documents.findMeaning(event.on) }
            is Event.LetRead -> run { documents.letRead(event.model) }
            Event.ReadAgain -> run { documents.readAgain() }
            Event.ClearKnowledge -> run { notice(""); documents.clear(); notice("Your documents are deleted from this phone.") }
            is Event.Allow -> run { allow(event.access, event.on) }
            is Event.OpenSettings -> run { modules.phoneSettings.use { it.open(event.page) } }
            Event.BecomeHome -> run { phone.becomeHome(); view.update { it.copy(isHome = phone.isHome) } }
            is Event.Fetch -> run { notice(""); keeper.fetch(event.offer) }
            is Event.StopFetch -> run { keeper.stop(event.offer) }
            Event.PickModel -> run { notice(""); keeper.pick() }
            is Event.Drop -> run { keeper.drop(event.use) }
            is Event.TryWords -> run { phrases.tryOut(event.words) }
            is Event.CheckPhrase -> run { phrases.check(event.phrase) }
            is Event.OpenCommand -> run { phrases.open(event.command); go(Page.COMMAND) }
            is Event.OpenPhrase -> run { phrases.open(event.command, event.phrase); go(Page.PHRASE) }
            is Event.SavePhrase -> run { if (phrases.save(event.phrase)) go(behind(Page.PHRASE)) }
            is Event.DropPhrase -> run { phrases.drop(event.phrase) }
            is Event.ResetCommand -> run { phrases.reset(event.command) }
            Event.ShareLog -> run { modules.logbook.use { it.share() } }
            Event.ClearLog -> run { modules.logbook.use { it.clear() }; showLog(); notice("The log is cleared.") }
            Event.LookForUpdate -> run { notice("Asking GitHub"); notice(if (updates.look()) "" else "You have the newest version.") }
            Event.TakeUpdate -> updating = run { updates.install() }
            Event.LeaveUpdate -> run { updating?.cancelAndJoin(); updates.later() }
            is Event.TryAgain -> run { modules.tryAgain(event.module); start() }
        }
    }

    /** Where the way back leads from [page]. */
    fun behind(page: Page): Page = when (page) {
        Page.HOME, Page.DRAWER, Page.SETTINGS, Page.SETUP, Page.WIDGETS -> Page.HOME
        Page.ADD_WIDGET -> Page.WIDGETS
        Page.AGENT -> Page.AGENTS
        Page.AGENT_TOOLS, Page.AGENT_KNOWLEDGE -> Page.AGENT
        Page.AGENT_SERVER -> Page.AGENT_TOOLS
        Page.TOOL_SERVER -> Page.TOOL_SERVERS
        Page.EDIT_SERVER -> if (view.value.choices.toolServers.any { it.id == view.value.toolServer?.id }) Page.TOOL_SERVER else Page.TOOL_SERVERS
        Page.SERVER_TOOLS -> Page.TOOL_SERVER
        Page.COLLECTION, Page.KNOWLEDGE_SETTINGS -> Page.KNOWLEDGE
        Page.DOCUMENT, Page.WEB_PAGE -> Page.COLLECTION
        Page.SEARCH_MODEL -> Page.KNOWLEDGE_SETTINGS
        Page.NOTE, Page.MEMORY_SETTINGS -> Page.MEMORY
        Page.COMMAND -> Page.PHRASES
        Page.PHRASE -> if (view.value.phraseDesk.command == null) Page.PHRASES else Page.COMMAND
        else -> Page.SETTINGS
    }

    private fun go(page: Page) {
        // The first setup has its own list of the same pages.
        val to = if (page == Page.SETTINGS && !view.value.choices.setUp) Page.SETUP else page
        val visits = if (to == Page.CONNECTIONS) modules.connection.use { it.visits() } else emptyList()
        if (to in MODEL_PAGES) { run { keeper.look() }; if (view.value.choices.server != null) run { upkeep.checkServer() } }
        if (to == Page.AGENT_TOOLS) run { borrowTools() }
        if (to == Page.KNOWLEDGE || to == Page.AGENT_KNOWLEDGE) run { documents.lookOnServer() }
        if (to in CLEAN_PAGES || view.value.page == Page.LOG) notice("")
        if (to == Page.LOG) run { showLog() }
        if (to == Page.PHRASES) phrases.show()
        if (to == Page.CALENDARS) run { showCalendars() }
        if (to == Page.ADD_WIDGET) run { val offers = modules.widgets.use { it.offers() }; view.update { it.copy(widgetOffers = offers) } }
        view.update { it.copy(page = to, visits = visits, granted = phone.granted, isHome = phone.isHome, isAssistant = isAssistant()) }
    }

    private suspend fun showLog() {
        val log = withContext(Dispatchers.IO) { modules.logbook.use { it.latest() } }
        view.update { it.copy(log = log) }
    }

    /** What a verbose log tells about the launcher as it is [now]. */
    private fun state(now: View) = "Page ${now.page}, on screen ${now.onScreen}, in use ${now.awake}, busy ${now.doing.isNotEmpty()}, listening ${now.listening}, question ${now.card != null}, bubble ${now.bubble}, allowed ${now.granted}, broken ${now.broken}"

    private suspend fun showCalendars() {
        phone.need(Access.CALENDAR)
        val calendars = modules.calendar.use { it.all() }
        view.update { it.copy(calendars = calendars, granted = phone.granted) }
    }

    /** Typed words answer the question on the screen when they fit it; otherwise they are a new request. */
    private fun typed(words: String) {
        if (!modules.communication.use { it.hear(words) }) ask { spoken = false; turn.answer(words, aloud = false) }
    }

    /** The microphone button: an answer while a question waits, a new request otherwise. */
    private suspend fun speak() {
        when {
            view.value.card == null -> { warmUp(); converse { upkeep.needModel(Use.HEAR); voice.listen() } }
            view.value.choices.tapOnly -> notice("You chose to say yes by tap only.")
            !view.value.listening && !consent.listen() -> notice("Please say yes or no, or tap.")
        }
    }

    /** Has a conversation by voice, which begins with what [hear] gives. */
    internal fun converse(hear: suspend () -> String?) = ask { talk(hear()) }

    /** Answers what was [said] and, if the person likes that, listens again until nothing more is said or the conversation is over. */
    private suspend fun talk(said: String?) {
        spoken = said != null
        var words = said
        try {
            while (words != null) words = aloud(words)
        } finally {
            spokenUntil = SystemClock.elapsedRealtime()
        }
    }

    /** The wake word to wait for as things are [now]; null for none. While a request is being answered, that needs the microphone. */
    private fun awaited(now: View): String? {
        val wanted = when (now.choices.wake) {
            Wake.NEVER -> false
            Wake.ON_SCREEN -> now.onScreen || now.bubble && now.awake
            Wake.ALWAYS -> now.awake
        }
        return now.choices.wakeWords.takeIf { wanted && now.doing.isEmpty() && now.ringing == null && Access.MICROPHONE in now.granted }
    }

    /** Waits for the wake word [words] and answers what is said after it. After a fault it rests a moment. */
    private suspend fun waitFor(words: String) {
        try {
            val coming = voice.listenAfter(words, ::comeForward) ?: return
            converse { voice.text(coming) }.join()
        } catch (problem: Problem) {
            notice(problem.message)
            delay(REST_MS)
        }
    }

    /** Has the server get ready to listen and speak, while the person is still talking. */
    private fun warmUp() = listOfNotNull(Use.HEAR, Use.SPEAK.takeIf { view.value.choices.speakReplies }).forEach { use -> run { upkeep.warmUp(use) } }

    /** The wake word was heard: over another app, the bubble is enough when it may be there. */
    private fun comeForward() {
        warmUp()
        go(Page.HOME)
        if (view.value.onScreen) return
        if (Access.BUBBLE in phone.granted) view.update { it.copy(bubble = true) } else phone.show()
    }

    /** Stays in the background only for the wake word and for the bubble. */
    private fun stay() = modules.presence.use {
        val waits = view.value.choices.wake == Wake.ALWAYS
        when {
            Access.MICROPHONE !in phone.granted || !waits && !view.value.bubble -> it.leave()
            view.value.onScreen -> it.stay(waits)
        }
    }

    private suspend fun showBubble(shown: Boolean) = withContext(Dispatchers.Main) {
        try {
            modules.bubble.use { if (shown) it.show() else it.hide() }
        } catch (problem: Problem) {
            notice(problem.message)
        }
    }

    private fun leaveBubble() {
        view.update { it.copy(bubble = false) }
        stay()
    }

    /** What is being downloaded: its name and percentage. It is looked at again whenever the launcher comes to the screen, as Android may have refused before. */
    private data class Carried(val download: Pair<String, Int>?, val onScreen: Boolean)

    private fun current(now: View): Pair<String, Int>? = now.offline.downloads.filter { it.problem.isEmpty() }.let { left -> left.find { it.started } ?: left.firstOrNull() }
        ?.let { it.offer.name to if (it.whole > 0) (100 * it.bytes / it.whole).toInt() else 0 }

    /** Keeps the launcher running as long as there is a [download]. */
    private fun carry(download: Pair<String, Int>?) = modules.presence.use { if (download == null) it.downloaded() else it.download(download.first, download.second) }

    /** Does [change] to the agents. When another one answers after that, the conversation with the last one is over: what it was told isn't for others. */
    private suspend fun meet(change: () -> Unit) {
        val before = view.value.choices.agent.talker
        change()
        if (view.value.choices.agent.talker == before) return
        request?.cancelAndJoin()
        turn.show()
    }

    private suspend fun choose(choices: Choices) {
        val before = view.value.choices.wake
        val theme = view.value.choices.theme
        upkeep.choose { now -> choices.copy(server = now.server, toolServers = now.toolServers, projectId = now.projectId, agents = now.agents, agentId = now.agentId, syncsMemory = now.syncsMemory, findsMeaning = now.findsMeaning, serverReads = now.serverReads, searchModel = now.searchModel) }
        if (choices.theme != theme) upkeep.shareTheme()
        if (choices.wake == before) return
        if (choices.wake != Wake.NEVER) phone.allow(Access.MICROPHONE)
        if (choices.wake == Wake.ALWAYS) phone.allow(Access.NOTIFY)
        view.update { it.copy(granted = phone.granted) }
        stay()
    }

    /**
     * Answers [words]. If there is a voice, it reads the whole answer, and the text shows when that begins to sound.
     * If the conversation goes on, gives what the person says next: they can say it while the answer is read.
     */
    private suspend fun aloud(words: String): String? {
        val hasVoice = hasVoice()
        try {
            val answer = turn.answer(words, aloud = true, held = hasVoice)
            val goesOn = view.value.choices.keepListening && !turn.over
            return when {
                hasVoice && goesOn -> voice.talk(answer, show = turn::reveal)
                hasVoice -> null.also { voice.say(answer, turn::reveal) }
                goesOn -> voice.listen()
                else -> null
            }
        } finally {
            turn.reveal()
        }
    }

    private fun hasVoice() = view.value.choices.speakReplies && (view.value.choices.speakModel.isNotEmpty() || modules.phoneCan(Use.SPEAK))

    /** Ends the request. The screen is free at once, also when an engine needs a moment to stop. */
    private fun stop() {
        request?.cancel()
        turn.reveal()
        view.update { it.copy(doing = "") }
    }

    /** Runs [work] as the one request, in place of any other. */
    private fun ask(work: suspend () -> Unit) = run {
        announcing?.cancel()
        request?.cancelAndJoin()
        request = run {
            view.update { it.copy(page = Page.HOME, notice = "", doing = "One moment", learned = null, found = emptyList()) }
            try { work() } finally { view.update { it.copy(doing = "", writing = "", thinking = emptyList()) } }
        }
    }

    /** Opens [app] straight away: tapping an icon needs no AI, voice, server or security check. */
    private fun open(app: App) {
        modules.links.use { it.open(app) }
        go(Page.HOME)
    }

    private fun pin(app: App, on: Boolean) = upkeep.choose { it.copy(pinned = if (on) (it.pinned + app.id).distinct().takeLast(MOST_PINNED) else it.pinned - app.id) }

    /** Earlier versions had no switches of their own: what Android had allowed by then stays on. */
    private fun keepSwitches() {
        val choices = view.value.choices
        if (choices.setUp && choices.switches.isEmpty()) upkeep.choose { it.copy(switches = android.granted.associateWith { true }) }
    }

    private suspend fun allow(access: Access, on: Boolean) {
        if (!phone.switch(access, on)) modules.phoneSettings.use { it.open(SettingsPage.THIS_APP) }
        view.update { it.copy(granted = phone.granted) }
    }

    private fun closeMenu() = view.update { it.copy(menu = null) }

    private fun notice(text: String) = view.update { it.copy(notice = text) }

    private fun run(work: suspend () -> Unit): Job = scope.launch {
        try { work() } catch (problem: Problem) { modules.detail("Told the person: ${problem.message}"); notice(problem.message) }
    }

    /** A fault of the orchestrator itself: the home screen must stay, whatever happens. */
    private fun unexpected(fault: Throwable) {
        modules.note("The orchestrator had a fault", fault)
        notice("Something went wrong. Please try again.")
    }

    private companion object {
        /** The pages that have models to choose from. */
        val MODEL_PAGES = setOf(Page.TALKING, Page.AGENTS, Page.AGENT, Page.KNOWLEDGE_SETTINGS, Page.SEARCH_MODEL)

        /** The pages that show what went wrong on them, and nothing from before. */
        val CLEAN_PAGES = setOf(Page.UPDATES, Page.BACKGROUND, Page.MEMORY, Page.MEMORY_SETTINGS, Page.KNOWLEDGE, Page.COLLECTION, Page.DOCUMENT, Page.WEB_PAGE, Page.KNOWLEDGE_SETTINGS, Page.SEARCH_MODEL, Page.TOOL_SERVERS, Page.TOOL_SERVER, Page.EDIT_SERVER)

        const val MOST_PINNED = 4
        const val REST_MS = 5_000L
        const val MOMENT_MS = 3_000L
        const val BLINK_MS = 700L
    }
}
