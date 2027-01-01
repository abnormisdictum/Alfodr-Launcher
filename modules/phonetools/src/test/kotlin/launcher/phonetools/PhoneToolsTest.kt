package launcher.phonetools

import java.time.LocalDate
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.Alert
import launcher.contracts.App
import launcher.contracts.Appointment
import launcher.contracts.Days
import launcher.contracts.Habit
import launcher.contracts.MailSearch
import launcher.contracts.Messenger
import launcher.contracts.Person
import launcher.contracts.Problem
import launcher.contracts.SettingsPage
import launcher.contracts.Shortcut
import launcher.contracts.AppAnswer
import launcher.contracts.AppQuestion
import launcher.contracts.AppReply
import launcher.contracts.Done
import launcher.contracts.Hands
import launcher.contracts.RingMode
import launcher.contracts.RunningTimer
import launcher.contracts.Said
import launcher.contracts.Verdict
import launcher.contracts.Wanted
import launcher.contracts.Whose
import java.time.LocalDateTime
import java.util.Locale
import launcher.contracts.Sim
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneToolsTest {
    private val maps = App("com.google.android.apps.maps", "Maps")
    private val spotify = App("com.spotify.music", "Spotify")
    private val notes = App("org.notes", "Simple Notes")
    private val apps = listOf(maps, spotify, notes, App("org.clock", "Clock"))
    private val shortcuts = listOf(Shortcut(notes, "new", "New note"), Shortcut(spotify, "find", "Search"))
    private val today = LocalDate.of(2026, 12, 24)
    private var off = emptySet<Access>()
    private var now = 0L
    private val tools = PhoneTools({ apps }, { shortcuts }, { off }, { today }, { now })
    private val dad = Person("Dad", "0147")

    /** Hands that only note what they are given. */
    private val hands = object : Hands {
        override var locked = false
        var missing: Access? = null
        val did = mutableListOf<Action.OnPhone>()
        val completed = mutableListOf<Action.OnPhone>()
        override suspend fun complete(action: Action.OnPhone, aloud: Boolean) = action.also { completed += it }.let { if (it is Action.Call) it.copy(to = dad) else it }
        override suspend fun act(action: Action.OnPhone, aloud: Boolean): Done { missing?.let { throw Problem("Not allowed.", denied = it) }; did += action; return Done("Done.") }
    }

    private fun wanted(words: Whose = Whose.AI) = Wanted(words, aloud = false, byAI = words != Whose.OWN)

    private suspend fun call(tool: String, vararg values: Pair<String, String>): AppReply = tools.open(tool, mapOf(*values), wanted(), hands)

    private fun action(tool: String, vararg values: Pair<String, String>) = Offers({ apps }, { shortcuts }, { today }).action(tool, mapOf(*values))

    private fun check(action: Action.OnPhone, words: Whose = Whose.OWN) = Rules.check(action, locked = false, words)

    @Test fun `what needs no yes is done at once`() = runTest {
        assertEquals("Done.", (call("torch", "value" to "on") as AppAnswer).text)
        assertEquals(listOf(Action.Torch(true)), hands.did)
    }

    @Test fun `a call waits for the yes, and then goes to exactly whom the question named`() = runTest {
        val question = call("call", "person" to "my father") as AppQuestion
        assertEquals("Call Dad?", question.card!!.title)
        assertTrue(hands.did.isEmpty())
        assertEquals("Done.", tools.answer(question.code, Said.YES, hands).text)
        assertEquals(listOf(Action.Call(dad)), hands.did)
        assertTrue("a code works once", tools.answer(question.code, Said.YES, hands).refused)
        assertEquals(1, hands.did.size)
    }

    @Test fun `nothing is done without a yes in time`() = runTest {
        for (said in listOf(Said.NO, Said.NOTHING)) assertTrue(tools.answer((call("call", "person" to "Dad") as AppQuestion).code, said, hands).refused)
        val late = call("call", "person" to "Dad") as AppQuestion
        now += 5 * 60_000 + 1
        assertTrue(tools.answer(late.code, Said.YES, hands).refused)
        assertTrue(tools.answer("made up", Said.YES, hands).refused)
        val locked = call("call", "person" to "Dad") as AppQuestion
        hands.locked = true
        assertTrue(runCatching { tools.answer(locked.code, Said.YES, hands) }.exceptionOrNull() is Problem)
        assertTrue(hands.did.isEmpty())
    }

    @Test fun `what is switched off is denied before anything else, and isn't offered`() = runTest {
        off = setOf(Access.READ_TEXTS)
        hands.locked = true
        val denied = call("read_sms", "days" to "nonsense") as AppAnswer
        assertTrue(denied.text.startsWith("Access denied. The user has switched off “Read texts”") && denied.refused)
        assertTrue(hands.completed.isEmpty())
        assertEquals(setOf("read_sms", "read_messages"), tools.all().filter { !it.lent.on }.map { it.lent.tool.name }.toSet())
    }

    @Test fun `access that turns out to be missing is denied too, but a person hears why`() = runTest {
        hands.missing = Access.BRIGHTNESS
        assertTrue((call("set_brightness", "value" to "50") as AppAnswer).run { refused && "Access denied" in text })
        assertEquals("Not allowed.", runCatching { tools.open(Action.Brightness(50), wanted(Whose.OWN), hands) }.exceptionOrNull()?.message)
        hands.missing = Access.PHONE
        assertTrue(tools.answer((call("call", "person" to "Dad") as AppQuestion).code, Said.YES, hands).run { refused && "Access denied" in text })
    }

    @Test fun `does nothing on a locked phone, and looks nothing up`() = runTest {
        hands.locked = true
        assertTrue(runCatching { call("torch", "value" to "on") }.exceptionOrNull() is Problem)
        assertTrue(runCatching { tools.open(Action.OpenApp(notes), wanted(Whose.OWN), hands) }.exceptionOrNull() is Problem)
        assertTrue(hands.completed.isEmpty() && hands.did.isEmpty())
    }

    @Test fun `takes which timer to stop`() {
        assertEquals(Action.StopTimer("12 minutes"), action("stop_timer", "timer" to "12 minutes"))
        assertEquals(Action.StopTimer(all = true), action("stop_timer", "timer" to "all"))
        assertEquals(Action.StopTimer(), action("stop_timer"))
    }

    @Test fun `reads days as people say them`() {
        mapOf("Thursday" to "2026-12-24", "next Thursday" to "2026-12-31", "the day after tomorrow" to "2026-12-26", "2026-12-27" to "2026-12-27", "3 March" to "2027-03-03", "March 3rd, 2028" to "2028-03-03", "the 31st of December" to "2026-12-31")
            .forEach { (said, date) -> assertEquals(said, LocalDate.parse(date), day(said, today)) }
        listOf("someday", "31 February", "the 99th", "").forEach { assertNull(it, day(it, today)) }
        assertEquals(Days(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 3)), days("next week", today))
        assertEquals(Days(LocalDate.of(2026, 12, 26), LocalDate.of(2026, 12, 27)), days("this weekend", today))
    }

    @Test fun `makes appointments`() {
        fun add(vararg values: Pair<String, String>) = (action("add_to_calendar", "title" to "Dentist", *values) as Action.AddAppointment).what
        val day = LocalDate.of(2026, 12, 25)
        assertEquals(Appointment("Dentist", day.atTime(15, 30), day.atTime(16, 30)), add("day" to "tomorrow", "time" to "3:30 pm"))
        assertEquals(Appointment("Dentist", day.atTime(23, 30), day.plusDays(1).atTime(0, 15)), add("day" to "Friday", "time" to "23:30", "length" to "45 minutes"))
        assertEquals(Appointment("Dentist", day.atStartOfDay(), day.plusDays(1).atStartOfDay(), allDay = true), add("day" to "2026-12-25"))
        assertThrows(Problem::class.java) { add("day" to "soon") }
        assertThrows(Problem::class.java) { add("day" to "tomorrow", "time" to "later") }
    }

    @Test fun `turns tool calls into actions and checks their values`() {
        assertEquals(Action.Timer(60, "Tea"), action("set_timer", "length" to "60", "label" to "Tea"))
        assertEquals(Action.Timer(720), action("set_timer", "length" to "twelve minutes"))
        assertEquals(Action.Alarm(6, 45), action("set_alarm", "time" to "a quarter to seven"))
        assertEquals(Action.Alarm(18, 30), action("set_alarm", "time" to "half past six pm"))
        assertEquals(Action.Alarm(12, 50), action("set_alarm", "time" to "ten to one"))
        assertEquals(Action.SendText(Person("Sam"), "Hi"), action("send_message", "person" to "Sam", "message" to "Hi", "language" to "English"))
        assertEquals(Action.OpenShortcut(Shortcut(notes, "new", "New note")), action("run_app_action", "id" to "org.notes/new"))
        assertEquals(Action.OpenSettings(SettingsPage.BLUETOOTH), action("phone_setting", "setting" to "bluetooth", "value" to "on"))
        assertThrows(Problem::class.java) { action("set_timer", "length" to "-5") }
        assertEquals(Action.Volume(20), action("phone_setting", "setting" to "sound", "value" to "20"))
        assertEquals(Action.Ring(RingMode.SILENT), action("phone_setting", "setting" to "sound", "value" to "silent"))
        assertThrows(Problem::class.java) { action("call") }
        assertThrows(Problem::class.java) { action("open_app", "app" to "Nothing like it") }
        assertThrows(Problem::class.java) { action("run_app_action", "id" to "intent://evil") }
        assertThrows(Problem::class.java) { action("delete_everything") }
    }

    @Test fun `opens only real web pages, and goes there the way that was asked for`() {
        assertEquals("https://example.org/a", tools.link(action("open_link", "address" to "https://example.org/a"))!!.address)
        listOf("intent://evil", "javascript:alert(1)", "file:///data", "https://a b", "tel:112").forEach { assertThrows(it, Problem::class.java) { action("open_link", "address" to it) } }
        assertEquals("google.navigation:q=Oslo&mode=w", tools.link(action("navigate", "place" to "Oslo", "way" to "walk"))!!.address)
        val other = tools.link((action("navigate", "place" to "Oslo") as Action.Navigate).copy(app = notes))!!
        assertEquals("geo:0,0?q=Oslo org.notes", "${other.address} ${other.app}")
        assertEquals(Action.Keep(Habit("place:home", "Address of home", "Main Street 1", "Main Street 1")), action("save_place", "name" to "Home", "address" to "Main Street 1"))
        assertEquals(Action.SearchMail(MailSearch("bill", since = "2026-12-23", unread = true)), action("search_mail", "words" to "bill", "since" to "yesterday", "unread" to "yes"))
    }

    @Test fun `takes SIM cards, weekdays and calendars`() {
        assertEquals(Action.Call(Person("Anna"), "work", speaker = true), action("call", "person" to "Anna", "sim" to "work", "speaker" to "yes"))
        assertEquals(Action.Alarm(7, 0, days = listOf(1, 5)), action("set_alarm", "time" to "7:00", "days" to "Mondays and Friday"))
        assertEquals("Family", (action("add_event", "title" to "Dentist", "day" to "friday", "calendar" to "Family") as Action.AddAppointment).said)
        assertEquals(Action.WriteInApp(Person("Sam"), null, "Hi"), action("write_in_app", "person" to "Sam", "message" to "Hi"))
        assertThrows(Problem::class.java) { action("write_in_app", "person" to "Sam", "message" to "Hi", "app" to "Fax") }
        assertThrows(Problem::class.java) { action("set_alarm", "time" to "7:00", "days" to "someday") }
        assertEquals(listOf(2, 1), tools.link(Action.Alarm(7, 0, days = listOf(1, 7)))!!.extras["android.intent.extra.alarm.DAYS"])
    }

    @Test fun `finds app actions`() {
        assertEquals("org.notes/new: New note (Simple Notes)", tools.find("make a new note"))
        assertTrue("No app action" in tools.find("xyz"))
    }

    @Test fun `makes links, with what was said kept inside them`() {
        assertEquals("google.navigation:q=a%26mode%3Dw", tools.link(Action.Navigate("a&mode=w"))!!.address)
        val link = tools.link(Action.WriteInApp(Person("Sam", "+44 7700 900162"), Messenger.WHATSAPP, "Hi & bye"))!!
        assertEquals("https://wa.me/447700900162?text=Hi%20%26%20bye com.whatsapp", "${link.address} ${link.app}")
        assertThrows(Problem::class.java) { tools.link(Action.WriteInApp(Person("Sam", "07700 900162"), Messenger.WHATSAPP, "Hi")) }
        assertNull(tools.link(Action.Torch(true)))
    }

    @Test fun `opens apps and sets timers without asking`() {
        listOf(Action.OpenApp(App("a", "A")), Action.Timer(60), Action.Alarm(7, 0), Action.Torch(true), Action.Navigate("home")).forEach { assertEquals(Verdict.Go, check(it)) }
    }

    @Test fun `always asks before reaching someone or keeping something`() {
        listOf(Action.Call(dad), Action.SendText(dad, "Hi"), Action.WriteInApp(dad, null, "Hi"), Action.Reply(Alert("Anna"), "Hi"), Action.AddAppointment(Appointment("x", LocalDateTime.MIN, LocalDateTime.MIN))).forEach { assertEquals(Verdict.Ask, check(it)) }
    }

    @Test fun `asks before anything leaves after reading other people's words`() {
        assertEquals(Verdict.Ask, check(Action.SearchWeb("secret"), words = Whose.PRIVATE))
        assertEquals(Verdict.Go, check(Action.Torch(true), words = Whose.PRIVATE))
        assertEquals(Whose.PRIVATE, Rules.wordsOf(Action.ReadNotifications()))
    }

    @Test fun `asks before what a stranger may have written leads anywhere`() {
        assertEquals(Verdict.Ask, check(Action.SearchWeb("secret"), words = Whose.STRANGE))
        assertEquals(Verdict.Ask, check(Action.ClearNotifications(), words = Whose.STRANGE))
    }

    @Test fun `asks before an AI ends or loses something, but does it at once for the person`() {
        val now = System.currentTimeMillis()
        val losing = listOf(Action.EndCall, Action.AnswerCall, Action.ClearNotifications(), Action.OpenNotification("Anna"), Action.SnoozeNotification("Anna", 5), Action.CopyText("x"), Action.StopTimer(timers = listOf(RunningTimer(now + 60_000, 60, ""))))
        losing.forEach { assertEquals("$it", Verdict.Go, check(it)); assertEquals("$it", Verdict.Ask, check(it, words = Whose.AI)) }
        assertEquals("it rings", Verdict.Go, check(Action.StopTimer(timers = listOf(RunningTimer(now - 1, 60, ""))), words = Whose.STRANGE))
        listOf(Action.Timer(60), Action.SearchWeb("x")).forEach { assertEquals(Verdict.Go, check(it, words = Whose.AI)) }
    }

    @Test fun `reads a number aloud only when there is no name`() {
        assertEquals("Call Dad? Mobile", spoken(Action.Call(Person("Dad", "0147", "Mobile"))))
        assertEquals("Call 0147?", spoken(Action.Call(Person("0147", "0147", ""))))
        assertEquals("Send this to Dad? Text message, Mobile My number is 0147", spoken(Action.SendText(Person("Dad", "0147", "Mobile"), "My number is 0147")))
    }

    @Test fun `names the SIM card before the yes`() {
        val card = question(Action.Call(Person("Anna", "0147"), sim = Sim(2, "Work", roaming = true)))
        assertEquals(listOf("Anna" to "0147", "SIM card" to "Work, abroad now: it may cost more"), card.details)
    }

    @Test fun `shows both languages of a translated message`() {
        val card = question(Action.SendText(Person("Lucía", "0118"), "Llego tarde.", "Spanish", "I'm late."))
        assertEquals(listOf("Lucía" to "Text message, 0118", "Will be sent, in Spanish" to "Llego tarde.", "What it says" to "I'm late."), card.details)
    }

    @Test fun `tells what is on`() {
        Locale.setDefault(Locale.UK)
        val today = LocalDate.of(2026, 12, 24)
        val dentist = Appointment("Dentist", today.atTime(9, 0), today.atTime(9, 30), place = "High Street")
        val holiday = Appointment("Christmas", today.plusDays(1).atStartOfDay(), today.plusDays(2).atStartOfDay(), allDay = true)
        assertEquals("Today, Thursday 24 December:\n09:00 to 09:30, Dentist, High Street\nTomorrow, Friday 25 December:\nAll day, Christmas", agenda(listOf(dentist, holiday), Days(today, today.plusDays(1)), today))
        assertEquals("Tomorrow, Friday 25 December: nothing in your calendar.", agenda(emptyList(), Days(today.plusDays(1)), today))
    }

    @Test fun `says lengths plainly`() {
        assertEquals("1 hour 30 minutes", length(5400))
        assertEquals("1 second", length(1))
    }
}
