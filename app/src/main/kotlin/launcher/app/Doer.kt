package launcher.app

import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import launcher.communication.doing
import launcher.communication.question
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.AppAnswer
import launcher.contracts.AppKind
import launcher.contracts.AppTool
import launcher.contracts.Attachment
import launcher.contracts.Domain
import launcher.contracts.Messenger
import launcher.contracts.Passage
import launcher.contracts.PickedFile
import launcher.contracts.Problem
import launcher.contracts.RingMode
import launcher.contracts.RunningTimer
import launcher.contracts.Verdict
import launcher.contracts.Whose

/**
 * What came of an action, in words. [words] is whose words are in it; [agreed] is false when the person said no. [pictures] show what [text] is about.
 * [settled] when another app has seen to it itself that the AI may have this, and [refused] when asking for the same again leads nowhere.
 */
class Outcome(val text: String, val words: Whose = Whose.OWN, val agreed: Boolean = true, val pictures: List<Attachment> = emptyList(), val settled: Boolean = false, val refused: Boolean = false)

/** Takes an action from a wish to its end: has it completed and checked, asks for the yes, and hands it to the module that does it. */
class Doer(private val modules: Modules, private val phone: Phone, private val consent: Consent, private val upkeep: Upkeep, private val memories: MemoryKeeper, private val documents: KnowledgeKeeper) {
    private val shelf = Shelf()
    private val reading = Reading(modules, phone, shelf, upkeep)
    private val completer = Completer(modules, phone, Decider(modules, consent, upkeep), reading, upkeep, shelf, documents)

    /** Tells the apps that ask the person themselves which chat it is, and nothing else about it. */
    private var mark = newMark()

    /** [aloud] when the person is talking rather than typing; [words] is whose words are behind the wish. */
    suspend fun perform(wish: Action, aloud: Boolean, words: Whose): Outcome = safely {
        if (wish is Action.UseAppTool && wish.tool.asks) return@safely passedOn(wish, aloud && !tapOnly())
        // Before anything is read or asked: a locked phone may be in anyone's hands.
        check(wish, words)
        val action = completer.complete(wish, aloud)
        if (check(action, words) == Verdict.Ask && !consent.agrees(action, aloud && !tapOnly())) return@safely Outcome("OK, I won't.", agreed = false)
        if (action is Action.UseServerTool) return@safely sentOut(action)
        Outcome(act(action, aloud), modules.security.use { it.wordsOf(action) }, pictures = picturesIn(action))
    }

    /** The app decides whether [wish] may be done and what needs a yes. The launcher only takes its question to the person, and their answer back. */
    private suspend fun passedOn(wish: Action.UseAppTool, aloud: Boolean): Outcome {
        val (tool, values) = wish
        val chat = mark
        val answer = AppAsking(
            open = { modules.appTools.useAside { it.open(tool, values, chat) } },
            ask = { question -> consent.agrees(question(tool.app.label, question.text), aloud) },
            answer = { question, said -> modules.appTools.useAside { it.answer(tool, values, chat, question.code, said) } },
            note = { modules.note("${tool.app.label} asked about ${tool.tool.name}, $it") },
        ).run()
        return Outcome(inWords(tool, answer), modules.security.use { it.wordsOf(wish) }, pictures = answer.files.filter { it.type.startsWith(PICTURE) }, settled = true, refused = answer.refused)
    }

    /** Has a tool server do [action]. What comes back are the words of strangers. */
    private suspend fun sentOut(action: Action.UseServerTool): Outcome {
        modules.note("${action.tool.server.called} is asked for ${action.tool.name}")
        val answer = modules.toolServers.use { it.use(action.tool, action.values) }
        return Outcome(answer.text, modules.security.use { it.wordsOf(action) }, pictures = answer.files)
    }

    private fun tapOnly() = modules.settings.use { it.read() }.tapOnly

    /** A fault in one action is told like anything else that goes wrong, so that it ends neither the request nor the launcher. */
    private suspend fun safely(work: suspend () -> Outcome): Outcome = try {
        work()
    } catch (known: Problem) {
        throw known
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (fault: Exception) {
        modules.note("An action had a fault", fault)
        throw Problem("That went wrong in the launcher. The debug log says more.", cause = fault)
    }

    /** Another chat begins, where nothing was read yet. */
    fun forget() {
        shelf.clear()
        mark = newMark()
    }

    private fun newMark() = UUID.randomUUID().toString()

    private fun check(action: Action, words: Whose): Verdict = modules.security.use { it.check(action, phone.isLocked, words) }.also { if (it is Verdict.No) throw Problem(it.why) }

    /** Does [action] and tells what came of it. */
    private suspend fun act(action: Action, aloud: Boolean): String {
        when (action) {
            is Action.OpenApp -> modules.links.use { it.open(action.app) }
            is Action.OpenShortcut -> modules.links.use { it.open(action.shortcut) }
            is Action.Call -> { phone.need(Access.PHONE); if (!modules.calls.use { it.call(action.to, action.sim, action.speaker) }) return "The number is in the phone app. Press the call button there." }
            is Action.CallInApp -> { phone.need(Access.PHONE); openLink(action, aloud) }
            is Action.CallVoicemail -> { phone.need(Access.PHONE); modules.calls.use { it.callVoicemail(action.sim) } }
            is Action.AnswerCall -> { phone.need(Access.ANSWER_CALLS); modules.calls.use { it.answer() } }
            is Action.EndCall -> { phone.need(Access.ANSWER_CALLS); modules.calls.use { it.end() } }
            is Action.SendText -> { phone.need(Access.SEND_TEXTS); modules.texts.use { it.send(action.to, action.text, action.sim) } }
            is Action.WriteInApp -> { if (action.app == Messenger.SIGNAL) modules.files.use { it.copy(action.text) }; openLink(action, aloud) }
            is Action.OpenMail -> modules.links.use { it.open(requireNotNull(action.app)) }
            is Action.UseServerTool -> throw Problem("The launcher doesn't know which server to ask.")
            is Action.Prefer -> throw Problem("The launcher doesn't know what to remember.")
            is Action.Keep -> upkeep.keep(action.habit)
            is Action.WriteGroup, is Action.SendFile, is Action.WriteEmail, is Action.AddContact, is Action.ChangeContact, is Action.Alarm, is Action.Navigate, is Action.Play, is Action.SearchWeb,
            is Action.DismissAlarm, is Action.SnoozeAlarm, is Action.ShowAlarms, is Action.ShowPlace, is Action.ShareText, is Action.OpenPage, is Action.OpenCamera -> openLink(action, aloud)
            is Action.Timer -> { phone.need(Access.NOTIFY); start(action) }
            is Action.StopTimer -> action.timers.forEach { timer -> modules.timers.use { it.stop(timer) } }
            is Action.FindAppointment -> return reading.appointments(action.words, action.days)
            is Action.FindFreeTime -> return reading.freeTimes(action.gap)
            is Action.ChangeAppointment -> modules.calendar.use { it.change(requireNotNull(action.old), requireNotNull(action.new), requireNotNull(action.which)) }
            is Action.DeleteAppointment -> modules.calendar.use { it.delete(requireNotNull(action.old), requireNotNull(action.which)) }
            is Action.AnswerInvitation -> modules.calendar.use { it.answer(requireNotNull(action.old), action.going) }
            is Action.EndConversation -> Unit
            is Action.SeeTimers -> return reading.timers()
            is Action.PressButton -> modules.notifications.use { it.press(requireNotNull(action.alert), action.button) }
            is Action.OpenNotification -> modules.notifications.use { it.open(requireNotNull(action.alert)) }
            is Action.SnoozeNotification -> modules.notifications.use { it.snooze(requireNotNull(action.alert), action.minutes) }
            is Action.Volume -> modules.phoneSettings.use { it.volume(action.percent, action.of) }
            is Action.Brightness -> { phone.need(Access.BRIGHTNESS); modules.phoneSettings.use { it.brightness(action.percent) } }
            is Action.Ring -> { if (action.mode == RingMode.SILENT) phone.need(Access.QUIET_MODE); modules.phoneSettings.use { it.ring(action.mode) } }
            is Action.Quiet -> {
                phone.need(Access.QUIET_MODE)
                modules.phoneSettings.use { it.quiet(action.on, action.minutes) }
                if (!action.on && modules.phoneSettings.use { it.stillQuiet() }) return "The launcher's own quiet mode is off, but you or another app turned one on too. The launcher can't turn that off."
            }
            is Action.Rotation -> { phone.need(Access.BRIGHTNESS); modules.phoneSettings.use { it.rotation(action.auto) } }
            is Action.ScreenTimeout -> { phone.need(Access.BRIGHTNESS); modules.phoneSettings.use { it.screenTimeout(action.seconds) } }
            is Action.PhoneStatus -> return reading.status()
            is Action.PressMedia -> modules.media.use { it.press(action.key) }
            is Action.NowPlaying -> return reading.playing()
            is Action.ChooseOutput -> modules.media.use { it.chooseOutput() }
            is Action.WhereAmI -> return reading.place()
            is Action.GiveFile -> return given(requireNotNull(action.file))
            is Action.CopyText -> modules.files.use { it.copy(action.text) }
            is Action.SaveText -> { val file = phone.newFile(action.name) ?: return "OK, I won't."; modules.files.use { it.save(action.text, file) } }
            is Action.SearchMail -> return reading.foundMail(action.wanted)
            is Action.ReadWholeMail -> return action.text
            is Action.SendMail -> { val note = modules.maildroid.useAside { it.send(requireNotNull(action.mail)) }; return listOf(doing(action), note).filter(String::isNotEmpty).joinToString(". ") }
            is Action.MoveMail -> modules.maildroid.useAside { it.move(requireNotNull(action.mail), requireNotNull(action.folder)) }
            is Action.DeleteMail -> modules.maildroid.useAside { it.delete(requireNotNull(action.mail), action.alsoOnServer) }
            is Action.AboutApp -> modules.links.use { it.about(action.app) }
            is Action.PreferApp -> throw Problem("The launcher doesn't know what to remember.")
            is Action.Torch -> modules.phoneSettings.use { it.torch(action.on) }
            is Action.OpenSettings -> modules.phoneSettings.use { it.open(action.page) }
            is Action.UseTheme -> { upkeep.choose { it.copy(theme = action.theme) }; upkeep.shareTheme() }
            is Action.Announce -> upkeep.choose { it.copy(sayWho = action.who) }
            is Action.Remember -> memories.learn(action.note, action.asked)
            is Action.Translate -> return completer.translate(action.text, action.language)
            is Action.ReadTexts -> return reading.texts(action)
            is Action.ReadMail -> return reading.mail(action.from)
            is Action.FindContact -> return reading.contact(action.name)
            is Action.ReadNotifications -> return reading.notifications(action.from)
            is Action.ClearNotifications -> { val some = reading.alerts(action.from); modules.notifications.use { it.clear(some) } }
            is Action.Reply -> modules.notifications.use { it.reply(action.to, action.text) }
            is Action.ReadCalendar -> return reading.agenda(action.days)
            is Action.ListCalendars -> return reading.calendarNames()
            is Action.AddAppointment -> modules.calendar.use { it.add(action.what, requireNotNull(action.calendar)) }
            is Action.RecentCalls -> return reading.calls(action.kind)
            is Action.SearchKnowledge -> return found(action.found)
            is Action.TellModel -> return action.text
            is Action.FindAppActions -> return modules.catalogue.use { it.find(action.words) }
            is Action.FindApp -> return if (action.kind == null) modules.catalogue.use { it.findApp(action.words) } else appsFor(action.kind!!).filter { it.contains(action.words, ignoreCase = true) }.joinToString("\n").ifEmpty { "There is no such app on this phone." }
            is Action.UseAppTool -> return inWords(action.tool, modules.appTools.useAside { it.use(action.tool, action.values) })
            is Action.SearchTools -> return choices(action.domain).joinToString("\n")
        }
        return doing(action)
    }

    /** What another app says, with the data behind it: an AI needs the ids in there for the next step. */
    private fun inWords(tool: AppTool, answer: AppAnswer): String {
        val whole = listOf(answer.text, answer.data.takeIf { it != "{}" }.orEmpty()).filter(String::isNotEmpty).joinToString("\n")
        return if (tool.domain == Domain.MESSAGES) modules.security.use { it.hideCodes(whole) } else whole
    }

    private fun start(timer: Action.Timer) {
        val now = System.currentTimeMillis()
        modules.timers.use { it.start(RunningTimer(now + timer.seconds * 1000L, timer.seconds, timer.label), now) }
    }

    /** What there is to choose from in one part of the phone, as far as the launcher may see it already. The names of mail accounts and calendars are private, so those aren't here. */
    private fun choices(domain: Domain): List<String> = when (domain) {
        Domain.CALLS, Domain.MESSAGES -> if (Access.SIM_CARDS in phone.granted) listOf("SIM cards: " + modules.sims.use { it.all() }.joinToString { it.name }) else emptyList()
        Domain.EMAIL -> listOf("Mail apps: " + appsFor(AppKind.MAIL).joinToString())
        Domain.PLACES -> listOf("Maps apps: " + appsFor(AppKind.MAPS).joinToString())
        Domain.MEDIA -> listOf("Music apps: " + appsFor(AppKind.MUSIC).joinToString())
        else -> emptyList()
    }

    private fun appsFor(kind: AppKind): List<String> = modules.links.use { it.appsFor(modules.catalogue.use { all -> all.sample(kind) }) }.map { it.label }

    /** What the AI is told of [file]: the words in it, or that it is a picture, which goes along by itself. */
    private fun given(file: PickedFile): String = when {
        isPicture(file) -> "The user gave the picture ${file.name}. It comes after this."
        file.type.startsWith("text/") || file.type == "application/json" -> "The file ${file.name}:\n" + modules.files.use { it.open(file) }.bufferedReader().use { reader -> CharArray(MOST_LETTERS).let { String(it, 0, reader.read(it).coerceAtLeast(0)) } }
        else -> throw Problem("The AI can look at pictures and plain text files, but not at ${file.name}.")
    }

    private fun isPicture(file: PickedFile) = file.type.startsWith(PICTURE)

    /** The pictures that go to the AI with what came of [action]. */
    private fun picturesIn(action: Action): List<Attachment> = when (action) {
        is Action.ReadWholeMail -> action.pictures
        is Action.GiveFile -> listOfNotNull(action.file?.takeIf(::isPicture)?.let(::attached))
        else -> emptyList()
    }

    private fun attached(file: PickedFile): Attachment {
        if (file.size > MOST_BYTES) throw Problem("${file.name} is too large to give to an AI: ${MOST_BYTES / 1_000_000} MB at most.")
        return Attachment(file.name, file.type, modules.files.use { it.open(file) }.use { it.readBytes() })
    }

    private suspend fun openLink(action: Action, aloud: Boolean) {
        val link = modules.catalogue.use { it.link(action) } ?: throw Problem("The launcher doesn't know how to do that.")
        val kind = kindOf(action)
        val app = if (link.app.isEmpty() && kind != null) completer.app(kind, "", aloud)?.id.orEmpty() else link.app
        modules.links.use { it.open(link.copy(app = app)) }
    }

    /** The kind of app that does [action], when the person may have several of them and one of their own choice. */
    private fun kindOf(action: Action): AppKind? = when (action) {
        is Action.Alarm, is Action.DismissAlarm, is Action.SnoozeAlarm, is Action.ShowAlarms -> AppKind.CLOCK
        is Action.ShowPlace -> AppKind.MAPS
        is Action.OpenPage -> AppKind.BROWSER
        is Action.ShareText -> AppKind.NOTES
        is Action.Play -> AppKind.MUSIC
        else -> null
    }

    /** What the AI is told of the [passages]. Those from this phone show on the screen too. */
    private fun found(passages: List<Passage>): String {
        documents.showFound(passages)
        return if (passages.isEmpty()) "Nothing in Knowledge fits these words." else passages.joinToString("\n\n") { "From ${it.source}: ${it.text}" }
    }

    private companion object {
        const val MOST_BYTES = 10_000_000L
        const val PICTURE = "image/"
        const val MOST_LETTERS = 20_000
    }
}
