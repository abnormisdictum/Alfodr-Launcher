package launcher.security

import java.time.LocalDateTime
import launcher.contracts.Action
import launcher.contracts.Alert
import launcher.contracts.App
import launcher.contracts.AppTool
import launcher.contracts.Appointment
import launcher.contracts.Asks
import launcher.contracts.Domain
import launcher.contracts.Passage
import launcher.contracts.Person
import launcher.contracts.RunningTimer
import launcher.contracts.ServerAsks
import launcher.contracts.ServerTool
import launcher.contracts.Tool
import launcher.contracts.ToolServer
import launcher.contracts.Verdict
import launcher.contracts.Whose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityTest {
    private val security = Security()
    private val dad = Person("Dad", "0147")

    private fun check(action: Action, locked: Boolean = false, words: Whose = Whose.OWN) = security.check(action, locked, words)

    @Test fun `opens apps and sets timers without asking`() {
        listOf(Action.OpenApp(App("a", "A")), Action.Timer(60), Action.Alarm(7, 0), Action.Torch(true), Action.Navigate("home")).forEach { assertEquals(Verdict.Go, check(it)) }
    }

    @Test fun `always asks before reaching someone or keeping something`() {
        listOf(Action.Call(dad), Action.SendText(dad, "Hi"), Action.WriteInApp(dad, null, "Hi"), Action.Reply(Alert("Anna"), "Hi"), Action.AddAppointment(Appointment("x", LocalDateTime.MIN, LocalDateTime.MIN))).forEach { assertEquals(Verdict.Ask, check(it)) }
    }

    @Test fun `an AI remembers what the person says without asking, unless they want that or others' words were read`() {
        assertEquals(Verdict.Go, check(Action.Remember("x"), words = Whose.AI))
        assertEquals(Verdict.Ask, check(Action.Remember("x", ask = true), words = Whose.AI))
        listOf(Whose.STRANGE, Whose.PRIVATE).forEach { assertEquals(Verdict.Ask, check(Action.Remember("x", asked = true), words = it)) }
    }

    @Test fun `asks before another app changes something, unless it says that it only looks`() {
        fun use(looks: Boolean) = Action.UseAppTool(AppTool(App("p", "Phone"), "door", Tool("x", ""), "X", Domain.CONTACTS, looks), emptyMap())
        assertEquals(Verdict.Ask, check(use(looks = false)))
        assertEquals(Verdict.Go, check(use(looks = true)))
        assertEquals(Whose.PRIVATE, security.wordsOf(use(looks = true)))
    }

    @Test fun `a tool server's tools need a yes as often as the person chose for that server`() {
        fun use(asks: ServerAsks, looks: Boolean, vararg values: Pair<String, String>) = Action.UseServerTool(ServerTool(ToolServer("1", asks = asks), "x", "X", Tool("x", ""), looks), mapOf(*values))
        assertEquals(listOf(Verdict.Ask, Verdict.Ask), listOf(true, false).map { check(use(ServerAsks.ALWAYS, it)) })
        assertEquals(listOf(Verdict.Go, Verdict.Ask), listOf(true, false).map { check(use(ServerAsks.CHANGES, it)) })
        assertEquals(listOf(Verdict.Go, Verdict.Go), listOf(true, false).map { check(use(ServerAsks.NEVER, it), words = Whose.PRIVATE) })
        assertEquals("private words may be on their way out", Verdict.Ask, check(use(ServerAsks.CHANGES, true, "query" to "secret"), words = Whose.PRIVATE))
        assertEquals("nothing goes out", Verdict.Go, check(use(ServerAsks.CHANGES, true), words = Whose.PRIVATE))
        assertTrue(check(use(ServerAsks.NEVER, true), locked = true) is Verdict.No)
        assertEquals("what it says is nobody's order", Whose.STRANGE, security.wordsOf(use(ServerAsks.NEVER, true)))
    }

    @Test fun `does nothing on a locked phone`() {
        assertTrue(check(Action.OpenApp(App("a", "A")), locked = true) is Verdict.No)
    }

    @Test fun `asks before anything leaves after reading other people's words`() {
        assertEquals(Verdict.Ask, check(Action.SearchWeb("secret"), words = Whose.PRIVATE))
        assertEquals(Verdict.Go, check(Action.Torch(true), words = Whose.PRIVATE))
        assertEquals(Whose.PRIVATE, security.wordsOf(Action.ReadNotifications()))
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

    @Test fun `asks before a model on the server gets private words`() {
        assertEquals(Verdict.Ask, check(Action.TellModel("secret", Domain.CALENDAR, Asks.ONCE_PER_PART), words = Whose.PRIVATE))
        listOf(Action.ListCalendars, Action.FindAppActions("Anna"), Action.NowPlaying).forEach { assertEquals(Whose.PRIVATE, security.wordsOf(it)) }
        assertEquals("the server has its own collections already", listOf(Whose.OWN, Whose.PRIVATE), listOf("", "id").map { security.wordsOf(Action.SearchKnowledge("rent", found = listOf(Passage("900 euros", "Lease", it)))) })
    }

    @Test fun `hides login codes`() {
        mapOf(
            "Your code is 482913." to "Your code is [code hidden].",
            "G-482913 is your Google verification code" to "[code hidden] is your Google verification code",
            "Messages, Bank, 5 minutes ago: Tu código es 482913" to "Messages, Bank, 5 minutes ago: Tu código es [code hidden]",
            "Login code: 482 913" to "Login code: [code hidden]",
            "Use A7K9Q2 as your one-time password" to "Use [code hidden] as your one-time password",
        ).forEach { (text, hidden) -> assertEquals(hidden, security.hideCodes(text)) }
    }

    @Test fun `leaves other messages as they are`() {
        listOf("See you at 1530 on platform 4", "Dinner is £1250 for the group", "Are you close?").forEach { assertEquals(it, security.hideCodes(it)) }
    }
}
