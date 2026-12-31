package launcher.app

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import android.graphics.Bitmap
import java.io.File
import launcher.apptools.AppNews
import launcher.contracts.CallAnswer
import launcher.contracts.Choices
import launcher.contracts.Event
import launcher.contracts.News
import launcher.contracts.Page
import launcher.contracts.SayWho
import launcher.contracts.Server
import launcher.contracts.Theme
import launcher.settings.SettingsHandler
import launcher.surroundings.Surroundings
import launcher.tile.SayWhoTile
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.AudioDeviceInfoBuilder

/** Someone calls, and a stand-in for the phone app tells the launcher. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi", shadows = [OpeningApps::class, SignedPackages::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CallsTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val fake = FakeLocalAI()
    private val phone = FakeLender("{}")
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApp
    private val view get() = app.view.value
    private val audio get() = app.getSystemService(AudioManager::class.java)
    private var choices = Choices(Server(fake.address, plainAllowed = true), theme = Theme.LIGHT, setUp = true, speakModel = "voice", sayWho = SayWho.ALWAYS)

    @Before fun phone() {
        fake.answers["GET /api/models/capabilities"] = """{"data":[{"id":"voice","capabilities":["FLAG_TTS"]}]}"""
        install(app, "org.notes" to "Notes")
        know("Sam Okafor" to "+447700900162")
        shadowOf(app as Application).grantPermissions(Manifest.permission.READ_CONTACTS)
        installLender(app, phone)
    }

    @After fun stop() = fake.close()

    private fun open() {
        SettingsHandler(app).write(choices)
        ActivityScenario.launch(MainActivity::class.java)
        waitFor("the apps") { view.apps.isNotEmpty() && !view.check.busy }
    }

    private fun waitFor(what: String, condition: () -> Boolean) = try { rule.waitUntil(10_000, condition) } catch (late: Throwable) { throw AssertionError("Waited in vain for $what: $view", late) }

    private fun rings(id: String = "c1", name: String = "Sam Okafor", state: String = "ringing") {
        phone.news = mapOf(AppNews.RINGING to """{"id":"$id","name":"$name","relation":"Your brother","state":"$state"}""")
        app.take(News("io.github.abnormisdictum.freewill.phone", AppNews.RINGING))
    }

    private fun used() = phone.asked.map { it.first }.filter { it != "set_theme" }

    private fun picture(name: String) {
        rule.waitForIdle()
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `says who calls after three seconds, with the ringing paused`() {
        open()
        rings()
        waitFor("the call") { view.ringing != null }
        picture("call-rings")
        assertEquals("the phone rings alone at first", emptyList<String>(), used())
        waitFor("its words") { fake.asked.any { it.first == "POST /v1/audio/speech" && "Sam Okafor is calling." in it.second } }
        assertEquals(listOf("pause_ringing"), used())
        assertEquals(listOf("c1"), phone.calls)
        rings(state = "over")
        waitFor("its end") { view.ringing == null }
        assertEquals("nobody answered, so nothing is done", listOf("pause_ringing"), used())
    }

    @Test fun `a tap picks up that very call, on the speaker without a headset`() {
        open()
        rings()
        waitFor("the call") { rule.onAllNodesWithText("Pick up").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Pick up").performClick()
        waitFor("the phone app") { used().isNotEmpty() }
        assertEquals("answer_call", used().single())
        assertEquals("yes", phone.asked.last().second.getString("speaker"))
        assertEquals(listOf("c1"), phone.calls)
        waitFor("a clear screen") { view.ringing == null }
    }

    @Test fun `declines first, and asks for the message then`() {
        open()
        rings()
        waitFor("the call") { rule.onAllNodesWithText("Decline with a message").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Decline with a message").performClick()
        // The stand-in server makes no sound, so the launcher may stop after the first sentence.
        waitFor("its words") { fake.asked.any { it.first == "POST /v1/audio/speech" && "Declined." in it.second } }
        assertEquals("decline_call", used().single())
        assertEquals("the words are never sent along", JSONObject().toString(), phone.asked.last().second.toString())
    }

    @Test fun `offers no message to someone who isn't in the contacts`() {
        open()
        rings(name = "A hidden number")
        waitFor("the call") { view.ringing != null }
        assertEquals(listOf(CallAnswer.PICK_UP, CallAnswer.DECLINE), view.ringing!!.answers)
    }

    @Test fun `follows the phone app only as long as the person wants that`() {
        phone.news = mapOf(AppNews.RINGING to "{}")
        open()
        waitFor("a subscription") { phone.listening.any { it.getString("method") == "subscriptions/listen" } }
        app.orchestrator.on(Event.Announce(SayWho.NEVER))
        waitFor("its end") { phone.listening.last().getJSONObject("params").getJSONObject("notifications").getJSONArray("resourceSubscriptions").length() == 0 }
        assertEquals(SayWho.NEVER, app.sayWho)
    }

    @Test fun `stays silent when that is polite`() {
        val now = Surroundings(app)
        assertNull(now.whySilent(SayWho.ALWAYS))
        assertEquals("no headset is connected", now.whySilent(SayWho.HEADSET))
        audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        assertEquals("the phone is muted", now.whySilent(SayWho.ALWAYS))
        shadowOf(audio).setOutputDevices(listOf(AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_WIRED_HEADSET).build()))
        assertNull(now.whySilent(SayWho.HEADSET))
        assertEquals("names are never said", now.whySilent(SayWho.NEVER))
        audio.mode = AudioManager.MODE_IN_CALL
        assertEquals("another call is going on", now.whySilent(SayWho.ALWAYS))
        audio.mode = AudioManager.MODE_NORMAL
        val notifications = app.getSystemService(NotificationManager::class.java)
        shadowOf(notifications).setNotificationPolicyAccessGranted(true)
        notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        assertEquals("Do Not Disturb is on", now.whySilent(SayWho.ALWAYS))
    }

    @Test fun `says and shows nothing while it shouldn't`() {
        choices = choices.copy(sayWho = SayWho.HEADSET)
        open()
        rings()
        Thread.sleep(500)
        assertNull(view.ringing)
        assertEquals(emptyList<String>(), used())
    }

    @Test fun `has a page in the settings, and a tile`() {
        open()
        app.orchestrator.on(Event.Go(Page.CALLS))
        waitFor("the page") { rule.onAllNodesWithText("With a headset only").fetchSemanticsNodes().isNotEmpty() }
        picture("calls-settings")
        val tile = Robolectric.buildService(SayWhoTile::class.java).create().get()
        listOf(SayWho.HEADSET, SayWho.NEVER, SayWho.ALWAYS).forEach { next ->
            tile.onClick()
            waitFor("$next") { app.sayWho == next }
        }
    }
}
