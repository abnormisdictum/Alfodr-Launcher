package launcher.communication

import launcher.contracts.Ringing
import launcher.contracts.Caller
import launcher.contracts.CallAnswer
import launcher.contracts.HeardAnswer
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.time.LocalDate
import java.util.Locale
import launcher.contracts.Action
import launcher.contracts.Appointment
import launcher.contracts.Card
import launcher.contracts.Choice
import launcher.contracts.Days
import launcher.contracts.Person
import launcher.contracts.ServerTool
import launcher.contracts.Sim
import launcher.contracts.Tool
import launcher.contracts.ToolServer
import launcher.contracts.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunicationTest {
    private val view = MutableStateFlow(View())
    private val communication = Communication(view)
    private val call = question(Action.Call(Person("Dad", "0147", "Mobile")))

    @Test fun `knows a yes, a no and neither`() {
        listOf("Yes.", "yeah", "Send it", "yes please", "OK, go ahead", "Call him").forEach { assertEquals(it, Said.YES, yesOrNo(it)) }
        listOf("No", "Don't send it", "don’t", "never mind", "yes, no wait", "cancel").forEach { assertEquals(it, Said.NO, yesOrNo(it)) }
        listOf("", "yes but tomorrow", "make it fifteen minutes", "it", "please", "the weather is nice").forEach { assertEquals(it, Said.UNCLEAR, yesOrNo(it)) }
    }

    @Test fun `the launcher's own words are never an answer`() {
        val own = "Call Dad? Mobile"
        listOf("yes", "Yes, please.", "Call Dad yes", "yeah mobile").forEach { assertEquals(it, Said.YES, yesOrNo(it, own)) }
        listOf("no", "Dad? No!", "stop").forEach { assertEquals(it, Said.NO, yesOrNo(it, own)) }
        listOf("Call", "call dad mobile", "", "call him", "OK", "yes but later").forEach { assertEquals(it, Said.UNCLEAR, yesOrNo(it, own)) }
        assertEquals("the message says yes itself", Said.UNCLEAR, yesOrNo("yes", "Send this to Dad? Yes, I am coming"))
    }

    @Test fun `reads a number aloud only when there is no name`() {
        assertEquals("Call Dad? Mobile", spoken(Action.Call(Person("Dad", "0147", "Mobile"))))
        assertEquals("Call 0147?", spoken(Action.Call(Person("0147", "0147", ""))))
        assertEquals("Send this to Dad? Text message, Mobile My number is 0147", spoken(Action.SendText(Person("Dad", "0147", "Mobile"), "My number is 0147")))
    }

    @Test fun `says which server gets what, before anything is sent there`() {
        val tool = ServerTool(ToolServer("1", "Home", "https://home.example:8123/api/mcp"), "HassTurnOn", "Turn on", Tool("home__HassTurnOn", ""), looks = false)
        question(Action.UseServerTool(tool, mapOf("name" to "Lamp", "area" to ""))).run {
            assertEquals("Let Home do “Turn on”?", title)
            assertEquals(listOf("name" to "Lamp", "area" to "(nothing)", "Sent to" to "home.example, outside this phone", "Tool" to "HassTurnOn"), details)
        }
        assertEquals("Let Home do “Turn on”? Lamp", spoken(Action.UseServerTool(tool, mapOf("name" to "Lamp"))))
    }

    @Test fun `knows which one is meant`() {
        val sams = listOf("Sam Okafor", "Sam Reyes", "Samira Lind")
        mapOf("the second one" to 1, "two" to 1, "number three" to 2, "Okafor" to 0, "Sam Reyes" to 1, "the first" to 0).forEach { (heard, at) -> assertEquals(heard, at, whichOne(heard, sams)) }
        listOf("Sam", "", "someone else").forEach { assertNull(it, whichOne(it, sams)) }
    }

    @Test fun `a tap answers the question`() = runTest {
        val answer = async { communication.confirm(call) }
        runCurrent()
        assertEquals("Call Dad?", (view.value.card as Card.Confirm).title)
        communication.answer(true)
        assertTrue(answer.await())
        assertNull(view.value.card)
    }

    @Test fun `a spoken no answers it too, and unclear words don't`() = runTest {
        val answer = async { communication.confirm(call) }
        runCurrent()
        assertFalse(communication.hear("what's the weather"))
        assertTrue(communication.hear("no"))
        assertFalse(answer.await())
    }

    @Test fun `a cancelled question leaves the screen`() = runTest {
        val answer = async { communication.confirm(call) }
        runCurrent()
        answer.cancel()
        runCurrent()
        assertNull(view.value.card)
        assertFalse(communication.hear("yes"))
    }

    @Test fun `a choice can be dropped`() = runTest {
        val answer = async { communication.choose(Card.Choose("Which?", listOf("A", "B"))) }
        runCurrent()
        communication.hear("never mind")
        assertNull(answer.await())
    }

    @Test fun `a choice can hold from now on`() = runTest {
        val answer = async { communication.choose(Card.Choose("Which SIM?", listOf("Work", "Home"), canKeep = true)) }
        runCurrent()
        communication.hear("always the second one")
        assertEquals(Choice(1, always = true), answer.await())
    }

    @Test fun `names the SIM card before the yes`() {
        val card = question(Action.Call(Person("Anna", "0147"), sim = Sim(2, "Work", roaming = true)))
        assertEquals(listOf("Anna" to "0147", "SIM card" to "Work, abroad now: it may cost more"), card.details)
    }

    @Test fun `shows both languages of a translated message`() {
        val card = question(Action.SendText(Person("Lucía", "0118"), "Llego tarde.", "Spanish", "I'm late."))
        assertEquals(listOf("Lucía" to "Text message, 0118", "Will be sent, in Spanish" to "Llego tarde.", "What it says" to "I'm late."), card.details)
    }

    @Test fun `says lengths and answers plainly, and never cuts a sentence`() {
        assertEquals("1 hour 30 minutes", length(5400))
        assertEquals("1 second", length(1))
        assertEquals("By 14 February. See the contract!\nMilk", spoken("**By 14 February.** See [the contract](http://x)!\n\n- Milk\n---"))
        assertEquals("I will look into that, Abnormis. It may take a while.", spoken("I will look into that, Abnormis. It may take a while."))
        assertEquals("", spoken("```\nval x = 1\n```"))
    }

    @Test fun `tells what is on`() {
        Locale.setDefault(Locale.UK)
        val today = LocalDate.of(2026, 12, 24)
        val dentist = Appointment("Dentist", today.atTime(9, 0), today.atTime(9, 30), place = "High Street")
        val holiday = Appointment("Christmas", today.plusDays(1).atStartOfDay(), today.plusDays(2).atStartOfDay(), allDay = true)
        assertEquals("Today, Thursday 24 December:\n09:00 to 09:30, Dentist, High Street\nTomorrow, Friday 25 December:\nAll day, Christmas", agenda(listOf(dentist, holiday), Days(today, today.plusDays(1)), today))
        assertEquals("Tomorrow, Friday 25 December: nothing in your calendar.", agenda(emptyList(), Days(today.plusDays(1)), today))
    }

    @Test fun `an answer to a call must be nothing else`() {
        listOf("Pick up.", "Pickup", "Answer it, please", "accept the call").forEach { assertEquals(it, HeardAnswer(CallAnswer.PICK_UP), callAnswer(it)) }
        listOf("Decline.", "Decline the call", "reject").forEach { assertEquals(it, HeardAnswer(CallAnswer.DECLINE), callAnswer(it)) }
        listOf("Decline with a message.", "Decline with message", "decline and send a text", "Decline with a message, please.").forEach { assertEquals(it, HeardAnswer(CallAnswer.DECLINE_AND_WRITE), callAnswer(it)) }
        listOf("Decline with a message. I will call you right back.", "Decline with message I will call you right back.", "decline with a message saying: i will call you right back.")
            .forEach { assertEquals(it, HeardAnswer(CallAnswer.DECLINE_AND_WRITE, "I will call you right back."), callAnswer(it)) }
        assertEquals("a message is never an order to pick up", CallAnswer.DECLINE_AND_WRITE, callAnswer("Decline with a message: pick up the kids")?.answer)
        listOf("", "yes", "up", "I'll pick up the kids", "don't pick up", "Pick up, decline, or decline with a message?", "a message", "who is it").forEach { assertNull(it, callAnswer(it)) }
    }

    @Test fun `asks about a call only when it hears, in words that answer nothing`() {
        val sam = Ringing(Caller("door", "c1", "Sam", "", true), CallAnswer.entries)
        assertEquals("Sam is calling. What shall I do?", announcement(sam, asks = true))
        assertEquals("Sam is calling.", announcement(sam, asks = false))
        listOf(announcement(sam, asks = true), callQuestionAgain(last = false)).forEach { own ->
            assertNull("its own voice is no answer", callAnswer(own))
            words(own).forEach { word -> assertNull(word, callAnswer(word)) }
        }
    }

    @Test fun `tells the person's words from its own`() {
        val own = "You have two appointments tomorrow. The first is at nine, with the dentist."
        assertNull(theirs(own, own))
        assertNull("a little heard wrongly", theirs("You have two appointments tomorrow, the fist is at nine.", own))
        assertEquals("cancel the second one please", theirs("cancel the second one please", own))
        assertEquals("Cancel it for me, please.", theirs("You have two. Cancel it for me, please.", own))
        assertEquals("I will call you right back", theirs("I will call you right back", "Declined. What shall I tell Sam?"))
        assertEquals("nothing of its own was in it", "tomorrow", theirs("tomorrow", ""))
        assertEquals("Move it to Friday then", theirs("You have two appointments tomorrow. Move it to Friday then", own, sure = true))
        assertNull(theirs("You have two appointments tomorrow. The first. Stop.", own))
        val call = "Sam Okafor is calling. What shall I do?"
        assertNull("a misheard name isn't an answer", theirs("Sam, okay.", call))
        assertEquals("Pick up.", theirs("Sam Okafur. Pick up.", call, sure = true))
        assertEquals("Stop.", theirs("Stop.", call))
    }
}
