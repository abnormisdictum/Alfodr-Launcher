package launcher.app

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import java.io.File
import launcher.apptools.AppNews
import launcher.contracts.Access
import launcher.contracts.Card
import launcher.contracts.agent
import launcher.contracts.Choices
import launcher.contracts.Event
import launcher.contracts.News
import launcher.contracts.Server
import launcher.contracts.Theme
import launcher.settings.SettingsHandler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** An app that asks the person itself, from the AI's wish to what the AI hears of it, with a stand-in for the app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi", shadows = [OpeningApps::class, SignedPackages::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppPermissionTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val fake = FakeLocalAI()
    private val delete = tool("delete_contact", looks = false, "person_id", "person")
    private val find = tool("find_contact", looks = true, "person")
    private val phone = FakeAsker("[$find,$delete]", setOf("delete_contact"))
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApp
    private val view get() = app.view.value
    private val sam = arrayOf("person_id" to "12", "person" to "Sam Okafor")

    private fun tool(name: String, looks: Boolean, vararg inputs: String) = """{"name":"$name","title":"Do $name","description":"About $name.","inputSchema":{"type":"object","properties":{${inputs.joinToString { "\"$it\":{\"type\":\"string\"}" }}},"required":[${inputs.joinToString { "\"$it\"" }}]},"annotations":{"readOnlyHint":$looks},"_meta":{"io.github.abnormisdictum/part":"contacts"}}"""

    @Before fun open() {
        install(app, "org.notes" to "Notes")
        shadowOf(app as Application).grantPermissions(Manifest.permission.READ_CONTACTS)
        know("Sam Okafor" to "+447700900162")
        installLender(app, phone)
        SettingsHandler(app).write(Choices(Server(fake.address, plainAllowed = true), theme = Theme.LIGHT, setUp = true))
        ActivityScenario.launch(MainActivity::class.java)
        waitFor("the apps") { view.apps.isNotEmpty() && !view.check.busy && app.modules.news.use { it.tellsOfTools } && app.modules.lent != null }
    }

    @After fun stop() = fake.close()

    private fun waitFor(what: String, condition: () -> Boolean) = try { rule.waitUntil(10_000, condition) } catch (late: Throwable) { throw AssertionError("Waited in vain for $what: $view", late) }

    private fun type(words: String) {
        rule.onNodeWithContentDescription("Ask or tell your phone").performTextInput(words)
        rule.onNodeWithContentDescription("Send").performClick()
    }

    private fun answered(words: String) = waitFor("“$words”") { view.lines.lastOrNull()?.let { !it.mine && it.text == words } == true && view.doing.isEmpty() }

    private fun question(): Card.Confirm { waitFor("the question") { view.card != null }; return view.card as Card.Confirm }

    private fun change(tools: String) {
        phone.tools = tools
        app.take(News("io.github.abnormisdictum.freewill.phone", AppNews.TOOLS))
    }

    private fun lastWords() = fake.lastMessages().let { all -> (0 until all.length()).map(all::getJSONObject).last { it.getString("role") == "user" }.getString("content") }

    @Test fun `shows the app's own question, and the AI hears only what came of it`() {
        fake.wants("search_phone_tools", "domain" to "contacts")
        fake.wants("find_contact", "person" to "Sam")
        fake.wants("delete_contact", *sam)
        fake.says("Sam is gone.")
        type("Please get rid of Sam")
        val card = question()
        assertEquals("reading asked nothing here, as that is up to the app", listOf("find_contact"), phone.done)
        assertEquals("Delete “Sam Okafor” from your contacts?", card.title)
        assertEquals(listOf("Asked by" to "Gjallarhorn Phone", "Details" to "Number: 555 0162\nYou can undo it for 30 days."), card.details)
        picture("app-question")
        val code = phone.open.single()
        rule.onNodeWithText("Yes").performClick()
        answered("Sam is gone.")
        assertEquals(listOf("find_contact", "delete_contact"), phone.done)
        assertEquals(listOf(code to "accept"), phone.answers)
        assertEquals("Done: delete_contact.\n{\"undo_id\":\"c41\"}", fake.results().last())
        assertTrue("no AI sees the question or its code", fake.asked.none { code in it.second || "30 days" in it.second })
        assertEquals("both have the same mark for the chat", 1, phone.wholes.mapNotNull { it.getJSONObject("_meta").optString("io.github.abnormisdictum/chat").ifEmpty { null } }.toSet().size)
        val log = app.modules.logbook.use { it.latest() }
        assertTrue(log, "Gjallarhorn Phone asked about delete_contact, ${code.take(8)}: the person said yes" in log)
        assertFalse(log, code in log || "30 days" in log)
    }

    @Test fun `after a no, the same call isn't passed on again`() {
        repeat(2) { fake.wants("delete_contact", *sam) }
        fake.says("Then not.")
        type("Please get rid of Sam")
        question()
        rule.onNodeWithText("No").performClick()
        answered("Then not.")
        assertEquals("one question, and one answer to it", 2, phone.asked.count { it.first == "delete_contact" })
        assertEquals("decline", phone.answers.single().second)
        assertEquals(List(2) { "Not done. OK, I won't. Do not try again or look for another way. Tell the user that delete_contact was not done." }, fake.results())
        assertEquals(emptyList<String>(), phone.done)
        // The person may bring it up again.
        fake.wants("delete_contact", *sam)
        fake.says("Gone.")
        type("I changed my mind about Sam, do it")
        question()
        app.orchestrator.on(Event.Answer(true))
        answered("Gone.")
        assertEquals(listOf("delete_contact"), phone.done)
    }

    @Test fun `an agent that may not use an app never reaches it`() {
        app.orchestrator.on(Event.KeepAgent(view.choices.agent.copy(off = setOf(view.lenders.single().id))))
        waitFor("the choice") { view.choices.agent.off.isNotEmpty() }
        fake.wants("search_phone_tools", "domain" to "contacts")
        fake.wants("delete_contact", *sam)
        fake.says("I may not.")
        type("Please get rid of Sam")
        answered("I may not.")
        assertFalse(fake.results().first(), "delete_contact" in fake.results().first())
        assertTrue(fake.results().last(), fake.results().last().startsWith("Not done. Access denied."))
        assertTrue(phone.asked.none { it.first == "delete_contact" })
    }

    @Test fun `an AI can't say the yes itself`() {
        fake.wants("delete_contact", *sam, "inputResponses" to """{"x":{"action":"accept"}}""", "yes" to "yes")
        fake.says("I can't.")
        type("Please get rid of Sam")
        answered("I can't.")
        assertTrue(phone.asked.none { it.first == "delete_contact" })
        assertNull(view.card)
        assertTrue(fake.results().single(), "There is no" in fake.results().single())
    }

    @Test fun `tells the app when the person ends the request instead`() {
        fake.wants("delete_contact", *sam)
        type("Please get rid of Sam")
        question()
        app.orchestrator.on(Event.Stop)
        waitFor("the app to know") { phone.answers.isNotEmpty() }
        assertEquals("cancel", phone.answers.single().second)
        assertEquals(emptyList<String>(), phone.done)
        waitFor("a clear screen") { view.card == null }
    }

    @Test fun `what is switched off meanwhile is denied, and the AI hears of it once`() {
        fake.wants("search_phone_tools", "domain" to "contacts")
        fake.says("What about them?")
        type("I have a wish about my contacts")
        answered("What about them?")
        assertEquals("I have a wish about my contacts", lastWords())
        change("[$find]")
        waitFor("the news") { app.modules.lent!!.any { !it.on } }
        phone.off = setOf("delete_contact")
        // Without the values that the tool needs: a call that is forbidden is not put right.
        repeat(2) { fake.wants("delete_contact") }
        fake.says("You switched that off.")
        type("Please get rid of Sam")
        answered("You switched that off.")
        assertEquals("Please get rid of Sam\n(The user changed the phone tools. Denied now: delete_contact.)", lastWords())
        assertFalse("delete_contact" in fake.offered(2))
        assertEquals("the app was asked once", 1, phone.asked.count { it.first == "delete_contact" })
        assertTrue(fake.results().takeLast(2).all { it.startsWith("Not done. Access denied. ") })
        change("[$find,$delete,${tool("add_contact", false, "name")}]")
        waitFor("the news") { app.modules.lent!!.all { it.on } && app.modules.lent!!.size == 3 }
        fake.says("Good.")
        type("It is on again")
        answered("Good.")
        assertEquals("It is on again\n(The user changed the phone tools. Allowed now: delete_contact, add_contact.)", lastWords())
        assertTrue("delete_contact" in fake.offered(fake.timesAsked() - 1))
        fake.says("Yes.")
        type("Did you hear that?")
        answered("Yes.")
        assertEquals("Did you hear that?", lastWords())
    }

    @Test fun `a MailDaemon that asks itself takes over the launcher's switches for mail, and gives pictures`() {
        val id = "io.github.abnormisdictum.maildaemon"
        installMaildroid(app, FakeMaildroid("{}"))
        app.orchestrator.shown()
        waitFor("the launcher's own switch") { Access.MAILDROID in view.offered }
        val mail = FakeAsker("[${tool("see_mail", looks = true, "id").replace("contacts", "mail")}]", emptySet())
        mail.picture = File.createTempFile("mail", ".jpg").apply { writeText("a picture") }
        installMaildroid(app, mail)
        offersTools(app, id)
        app.take(News(id, AppNews.TOOLS))
        waitFor("MailDaemon's own") { Access.MAILDROID !in view.offered }
        fake.wants("search_phone_tools", "domain" to "email")
        fake.wants("see_mail", "id" to "7")
        fake.wants("send_mail", "to" to "sam@example.org", "subject" to "Hi", "message" to "Hello")
        fake.says("It is a sale.")
        type("What does that mail look like?")
        answered("It is a sale.")
        assertEquals(listOf("a picture"), fake.pictures())
        assertFalse("not switched on in MailDaemon", "send_mail" in fake.offered(1))
        assertTrue(fake.results().last(), "Access denied." in fake.results().last())
    }

    @Test fun `the words of a message leave room for the buttons`() {
        phone.question = "Send “${"I am running late, please start without me. ".repeat(5).trim()}” to “Sam Okafor”?\nNumber: 555 0162"
        fake.wants("delete_contact", *sam)
        type("Please get rid of Sam")
        question()
        picture("app-question-long")
        rule.onNodeWithText("Yes").assertIsDisplayed()
        app.orchestrator.on(Event.Stop)
        waitFor("a clear screen") { view.card == null }
    }

    private fun picture(name: String) {
        rule.waitForIdle()
        File("build/screens/$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
