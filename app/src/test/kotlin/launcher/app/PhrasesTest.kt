package launcher.app

import java.time.LocalDate
import launcher.catalogue.Catalogue
import launcher.contracts.Action
import launcher.contracts.Alert
import launcher.contracts.App
import launcher.contracts.Days
import launcher.contracts.Messenger
import launcher.contracts.Person
import launcher.contracts.SettingsPage
import launcher.contracts.Theme
import launcher.phrases.Phrases
import org.junit.Assert.assertEquals
import org.junit.Test

/** What people can say with the phrases that the launcher comes with: the phrases and the catalogue together. */
class PhrasesTest {
    private val spotify = App("com.spotify.music", "Spotify")
    private val notes = App("org.notes", "Simple Notes")
    private val phrases = Phrases()
    private val catalogue = Catalogue({ listOf(App("com.google.android.apps.maps", "Maps"), spotify, notes, App("org.clock", "Clock")) }, { LocalDate.of(2026, 12, 24) }, { emptyList() }, { emptyList() }, { emptyList() })

    private fun meaning(words: String) = phrases.meanings(words, phrases.all(emptyMap())).firstNotNullOfOrNull(catalogue::command)

    private fun said(expected: Action?, vararg words: String) = words.forEach { assertEquals(it, expected, meaning(it)) }

    @Test fun `understands timers`() {
        said(Action.Timer(540), "Set a timer for nine minutes", "set a 9 minute timer", "Timer for 9 minutes.")
        said(Action.Timer(540, "Pasta"), "Set a timer for the pasta, nine minutes")
        said(Action.Timer(5400), "set a timer for an hour and a half", "set a timer for 1 hour 30 minutes")
        said(Action.Timer(1800), "set a timer for half an hour")
        said(Action.Timer(1500), "Set a twenty-five minute timer")
        said(null, "set a timer")
    }

    @Test fun `understands which timer to stop`() {
        said(Action.StopTimer(), "stop the timer", "Cancel my timer.", "Please turn off the timer")
        said(Action.StopTimer("pasta"), "Stop the pasta timer", "cancel the timer called pasta")
        said(Action.StopTimer("5 minutes"), "stop the five minute timer", "cancel the timer for 5 minutes")
        said(Action.StopTimer("1 minute"), "stop the one minute timer")
        said(Action.StopTimer(all = true), "stop all timers", "cancel my timers")
        said(null, "stop the timer and set one for 5 minutes", "stop the alarm")
    }

    @Test fun `understands the end of a conversation`() {
        said(Action.EndConversation, "That's all.", "No, that’s all, thanks", "Okay, thank you, goodbye!", "stop listening", "End the conversation", "I'm done for now")
        said(null, "No", "Thanks", "That's all wrong", "Is that all?", "How do I say goodbye politely?")
    }

    @Test fun `understands questions about what is set`() {
        said(Action.SeeTimers, "What timer did I set?", "what timers did I just set", "How long is left on my timer?", "is there a timer running", "Do I have any timers?")
        said(Action.SeeTimers, "What did I just set?", "What reminders did I just set?", "how much time is left", "When is my next alarm?", "What alarms are set?", "Did you set the timer?", "Show my timers", "check my timer")
        said(null, "How do I set a timer?", "What is a good timer app?", "What reminders do I have about the dentist?")
        said(Action.Timer(300), "Set my timer for 5 minutes")
    }

    @Test fun `understands alarms`() {
        said(Action.Alarm(7, 30), "Set an alarm for 7:30", "wake me up at seven thirty", "set an alarm for 7.30 am")
        said(Action.Alarm(18, 0), "set an alarm for 6 pm")
        said(null, "wake me up at 7 tomorrow", "set an alarm for 7 on Monday")
    }

    @Test fun `understands messages`() {
        said(Action.SendText(Person("Sam"), "I'm running ten minutes late"), "Text Sam that I’m running ten minutes late", "send a text to Sam saying I'm running ten minutes late.")
        said(Action.SendText(Person("Lucía"), "I'm late", "Spanish"), "Text Lucía in Spanish that I'm late")
        said(Action.WriteInApp(Person("Sam Okafor"), Messenger.WHATSAPP, "On my way"), "WhatsApp Sam Okafor: on my way")
        said(null, "text Sam")
    }

    @Test fun `understands calls, apps, places and music`() {
        said(Action.Call(Person("Dad")), "Call Dad", "ring Dad!")
        said(null, "Call her again.", "call Dad again", "Text him that I am late")
        said(Action.OpenApp(notes), "open simple notes", "Open the notes app", "launch simplenotes")
        said(Action.Navigate("home"), "take me home")
        said(Action.Navigate("Kings Cross"), "Navigate to Kings Cross")
        said(Action.Play("something calm"), "Play something calm")
        said(Action.Play("Nina Simone", spotify), "play Nina Simone on Spotify")
        said(null, "open the thing I used yesterday", "take me home, and play something calm")
    }

    @Test fun `understands the phone's settings`() {
        said(Action.OpenSettings(SettingsPage.WIFI), "turn off the wifi", "Turn Wi-Fi off", "open wifi settings")
        said(Action.Torch(true), "torch on", "turn on the flashlight")
        said(Action.Torch(false), "turn the torch off")
        said(Action.Volume(40), "set the volume to forty percent", "volume 40")
        said(Action.UseTheme(Theme.DARK), "switch to dark", "Switch to dark mode")
    }

    @Test fun `understands questions about the calendar`() {
        val today = LocalDate.of(2026, 12, 24)
        said(Action.ReadCalendar(Days(today)), "What's on my calendar?", "what's on today", "Read my agenda")
        said(Action.ReadCalendar(Days(today.plusDays(1))), "What's on tomorrow?", "what do I have tomorrow", "show me my calendar for tomorrow", "Am I free on Friday?")
        said(Action.ReadCalendar(Days(today, today.plusDays(3))), "What's on this week?")
        said(null, "what's on TV tonight", "what's on tomorrow and who is coming", "what do I have to pay")
    }

    @Test fun `understands notifications`() {
        said(Action.ReadNotifications(), "Read my notifications", "Do I have any new notifications?", "what are my notifications", "Any notifications?")
        said(Action.ReadNotifications("WhatsApp"), "Show me my notifications from WhatsApp")
        said(Action.ClearNotifications(), "Clear all my notifications", "dismiss notifications")
        said(Action.Reply(Alert("Anna"), "On my way"), "Reply to Anna: on my way", "reply to Anna that on my way", "Reply to Anna with on my way")
        said(Action.Reply(Alert("Anna"), "On my way", "Spanish"), "Reply to Anna in Spanish: on my way")
        said(null, "read my notifications and call Dad", "turn off notifications", "what is a notification")
    }

    @Test fun `understands translations`() {
        said(Action.Translate("where is the pharmacy", "Spanish"), "How do I say ‘where is the pharmacy’ in Spanish?".replace('‘', '\'').replace('’', '\''), "translate where is the pharmacy into spanish")
    }

    @Test fun `leaves questions to the AI`() = said(null, "When is the boiler service due?", "What can I cook tonight?", "tell me a story", "Call me an optimist and explain why")
}
