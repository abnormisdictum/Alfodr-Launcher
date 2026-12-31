package launcher.settings

import android.content.Context
import launcher.contracts.Access
import launcher.contracts.Agent
import launcher.contracts.agent
import launcher.contracts.standIn
import launcher.contracts.Asks
import launcher.contracts.Blank
import launcher.contracts.Choices
import launcher.contracts.Command
import launcher.contracts.Phrase
import launcher.contracts.DrawerStyle
import launcher.contracts.Habit
import launcher.contracts.Learns
import launcher.contracts.Pause
import launcher.contracts.PhoneUse
import launcher.contracts.PlacedWidget
import launcher.contracts.SayWho
import launcher.contracts.Server
import launcher.contracts.ServerAsks
import launcher.contracts.Theme
import launcher.contracts.ToolServer
import launcher.contracts.Use
import launcher.contracts.Wake
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsTest {
    private val store = RuntimeEnvironment.getApplication().getSharedPreferences("test", Context.MODE_PRIVATE)
    private val settings = SettingsHandler(store, String::reversed, String::reversed)

    @Test fun `starts with nothing chosen`() = assertEquals(Choices(), settings.read())

    @Test fun `keeps every choice`() {
        val choices = Choices(Server("https://ai", "secret", true), listOf(ToolServer("t", "Home", "https://home/api/mcp", "hidden", plainAllowed = true, on = true, asks = ServerAsks.NEVER), ToolServer("u")), listOf(Agent("1", "Home", "Be brief.\nCall me Sam.", "a", showThinking = true, off = setOf("CALLS", "x.y"), outside = setOf("t/turn_on")), Agent("2", "", onPhone = true)), "2", "2", "b", "c", "d", speakReplies = false, tapOnly = true, Theme.BLACK, listOf("x.y", "z"), setUp = true, "p1", mapOf(Use.HEAR to PhoneUse.WHEN_AWAY, Use.SPEAK to PhoneUse.NEVER), anyNetwork = true, DrawerStyle.GRID, listOf(PlacedWidget(7, "Clock: Big clock", 120), PlacedWidget(9, "Notes", 60)), Wake.ALWAYS, "Okay Launcher", Pause.LONG, keepListening = true, chatMinutes = 90, saveCommands = true, keepsMemory = false, learns = Learns.ASK, syncsMemory = true, findsMeaning = true, serverReads = true, searchModel = "granite", calendarsOff = setOf(3, 12), calendarToFill = 7, switches = mapOf(Access.PHONE to true, Access.LOCATION to false), asks = Asks.ONCE_PER_CHAT, habits = listOf(Habit("sim for calls:+46", "SIM card for calls to Anna", "2", "Work, \"new\"")), fixedPhrases = true, phrases = mapOf(Command.CALL to emptyList(), Command.VOLUME to listOf(Phrase(Command.VOLUME, "movie “time”, 9", mapOf(Blank.NUMBER to "20")))), commandsOff = setOf(Command.PLAY, Command.END), sayWho = SayWho.NEVER, hearCalls = false, hearLocked = true, verbose = true, lookEvery = 15, nextLook = 9, background = "1.jpg")
        settings.write(choices)
        assertEquals(choices, settings.read())
    }

    @Test fun `the one choice of earlier versions counts for each use until it has its own`() {
        store.edit().putString("phoneUse", "ALWAYS").commit()
        assertEquals(mapOf(Use.HEAR to PhoneUse.ALWAYS, Use.SPEAK to PhoneUse.ALWAYS), settings.read().phoneUse)
        settings.write(settings.read().run { copy(phoneUse = phoneUse + (Use.HEAR to PhoneUse.NEVER)) })
        assertEquals(mapOf(Use.HEAR to PhoneUse.NEVER, Use.SPEAK to PhoneUse.ALWAYS), settings.read().phoneUse)
    }

    @Test fun `what was written for an agent of earlier versions goes to the first agent, once`() {
        store.edit().putString("agent", "a1").putString("agentOpening", "You are Luna.").putString("wishes", "Be brief.").putString("phoneUse.CHAT", "ALWAYS").commit()
        repeat(2) { SettingsHandler(store, { it }, { it }).read().run {
            assertEquals(listOf(Agent("1", behaviour = "You are Luna.\nBe brief."), Agent("2", "On this phone", "You are Luna.\nBe brief.", onPhone = true)), agents)
            assertEquals("1" to "2", agent.id to standIn?.id)
        } }
        assertFalse(store.contains("agentOpening"))
    }

    @Test fun `the assistant of earlier versions becomes the first agent`() {
        store.edit().putString("chatModel", "llama").putString("wishes", "Be brief.").putBoolean("showThinking", true).putString("phoneUse", "ALWAYS").commit()
        SettingsHandler(store, { it }, { it }).read().run {
            assertEquals(listOf(Agent("1", "Assistant", "Be brief.", "llama", onPhone = true, showThinking = true)), agents)
            assertEquals(PhoneUse.ALWAYS, phoneUse[Use.HEAR])
        }
    }

    @Test fun `never writes the key as it is`() {
        settings.write(Choices(Server("https://ai", "secret"), listOf(ToolServer("t", key = "hidden"))))
        assertFalse(store.all.values.any { "secret" in it.toString() || "hidden" in it.toString() })
    }

    @Test fun `a key that can't be read is asked for again`() {
        settings.write(Choices(Server("https://ai", "secret")))
        assertEquals(Server("https://ai", ""), SettingsHandler(store, { it }, { error("gone") }).read().server)
    }
}
