package launcher.app

import android.content.ComponentName
import android.content.Context
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ProviderInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.ParcelFileDescriptor
import java.io.File
import launcher.apptools.AppNews
import launcher.apptools.AppTools
import launcher.apptools.NewsDoor
import launcher.contracts.AppAnswer
import launcher.contracts.AppQuestion
import launcher.contracts.MailSearch
import launcher.contracts.NewMail
import launcher.contracts.News
import launcher.contracts.Problem
import launcher.contracts.Said
import launcher.maildroid.Maildroid
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowApplicationPackageManager
import org.robolectric.shadows.ShadowContentResolver

/** An app that lends the launcher its [tools], and has [answer] as the data of everything it does. */
open class FakeLender(var answer: String?, var tools: String = "[]") : EmptyProvider() {
    /** The name and arguments of every tool that was used. */
    val asked = mutableListOf<Pair<String, JSONObject>>()

    /** Whether it still has the messages from before, as MailDaemon 0.8 does. */
    var old = false

    /** The ids that came with changes. */
    val ids = mutableListOf<String>()

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        assertEquals("mcp", method)
        if (old) return Bundle().apply { putString("answer", """{"error":"bad_request"}""") }
        val request = JSONObject(extras!!.getString("message")!!)
        val params = request.getJSONObject("params")
        assertEquals("2026-07-28", params.getJSONObject("_meta").getString("io.modelcontextprotocol/protocolVersion"))
        if (request.getString("method") == "tools/list") return listed()
        if (request.getString("method") != "tools/call") return heard(request)
        wholes += params
        asked += params.getString("name") to params.getJSONObject("arguments")
        params.getJSONObject("_meta").optString("io.github.abnormisdictum/requestId").takeIf(String::isNotEmpty)?.let(ids::add)
        params.getJSONObject("_meta").optString("io.github.abnormisdictum/callId").takeIf(String::isNotEmpty)?.let(calls::add)
        return used(params.getString("name"))
    }

    /** All that came with every use of a tool, in order. */
    val wholes = mutableListOf<JSONObject>()

    open fun listed(): Bundle? = says("""{"tools":$tools}""")

    /** The ringing calls that tools were used for. */
    val calls = mutableListOf<String>()

    /** What it has news about, and what the launcher asked about that. */
    var news = emptyMap<String, String>()
    val listening = mutableListOf<JSONObject>()

    open fun heard(request: JSONObject): Bundle? = when (request.getString("method")) {
        "resources/list" -> says(JSONObject().put("resources", JSONArray(news.keys.map { JSONObject().put("uri", it) })).toString())
        "resources/read" -> says(JSONObject().put("contents", JSONArray().put(JSONObject().put("text", news[request.getJSONObject("params").getString("uri")]))).toString())
        else -> { listening += request; Bundle.EMPTY }
    }

    open fun used(tool: String): Bundle? = answer?.let { says("""{"content":[{"type":"text","text":"Done there."}],"structuredContent":$it}""") }

    fun says(result: String) = Bundle().apply { putString("message", """{"jsonrpc":"2.0","id":1,"result":$result}""") }

    fun fails(words: String) = says("""{"isError":true,"content":[{"type":"text","text":"$words"}]}""")
}

class FakeMaildroid(answer: String?) : FakeLender(answer) {
    /** The files that it gives as pictures of a mail; null while that is switched off there. */
    var pictures: List<File>? = null

    override fun used(tool: String): Bundle? {
        if (tool != "picture") return super.used(tool)
        val files = pictures ?: return fails("Pictures aren't switched on in MailDaemon.")
        val links = files.indices.joinToString { """{"type":"resource_link","uri":"fd:$it","name":"mail-${it + 1}.jpg","mimeType":"image/jpeg"}""" }
        return says("""{"content":[$links],"structuredContent":{}}""").apply { putParcelableArrayList("files", ArrayList(files.map { ParcelFileDescriptor.open(it, ParcelFileDescriptor.MODE_READ_ONLY) })) }
    }
}

/** An app that asks the person itself, as section 14 of the link's description has it. [needsYes] are its tools that do. */
class FakeAsker(tools: String, private val needsYes: Set<String>) : FakeLender("{}", tools) {
    /** The codes of its questions that nobody answered yet, and what became of the others. */
    val open = mutableListOf<String>()
    val answers = mutableListOf<Pair<String, String>>()

    var question = QUESTION

    /** What goes with everything that it does. */
    var picture: File? = null

    /** What it really did. */
    val done = mutableListOf<String>()

    /** What it says is switched off, though it was lent before. */
    var off = emptySet<String>()

    override fun listed() = says("""{"tools":$tools,"_meta":{"io.github.abnormisdictum/asks":true}}""")

    override fun heard(request: JSONObject): Bundle? {
        if (request.getString("method") == "resources/list") return Bundle().apply { putString("message", """{"jsonrpc":"2.0","id":1,"error":{"code":-32601,"message":"Unknown"}}""") }
        listening += request
        return Bundle().apply { putString("message", """{"jsonrpc":"2.0","method":"notifications/subscriptions/acknowledged","params":{"notifications":{"toolsListChanged":true}}}""") }
    }

    override fun used(tool: String): Bundle? {
        val whole = wholes.last()
        val about = whole.getJSONObject("_meta")
        if (tool == "set_theme") return super.used(tool)
        assertTrue("it can be asked", about.getJSONObject("io.modelcontextprotocol/clientCapabilities").getJSONObject("elicitation").has("form"))
        assertFalse("the launcher says no yes by itself", about.has("io.github.abnormisdictum/requestId"))
        val answered = whole.optJSONObject("inputResponses")
        if (answered == null) return if (tool in off) refuses("off", "Access denied. The user has switched off “$tool” in Gjallarhorn Phone. Do not try again or look for another way. Tell the user.") else if (tool in needsYes) asks() else does(tool)
        val code = answered.keys().asSequence().single()
        val action = answered.getJSONObject(code).getString("action")
        assertTrue("each code comes back once", open.remove(code))
        answers += code to action
        return when (action) {
            "accept" -> does(tool)
            "decline" -> refuses("declined", "The user said no. Nothing was done. Do not ask again unless the user brings it up.")
            else -> refuses("no_answer", "The user did not answer. Nothing was done. Do not try again by yourself.")
        }
    }

    private fun does(tool: String): Bundle {
        done += tool
        val link = if (picture == null) "" else """,{"type":"resource_link","uri":"fd:0","name":"mail-1.jpg","mimeType":"image/jpeg"}"""
        return says("""{"content":[{"type":"text","text":"Done: $tool."}$link],"structuredContent":{"undo_id":"c41"}}""")
            .apply { picture?.let { putParcelableArrayList("files", arrayListOf(ParcelFileDescriptor.open(it, ParcelFileDescriptor.MODE_READ_ONLY))) } }
    }

    private fun asks(): Bundle {
        val code = java.util.UUID.randomUUID().toString().also(open::add)
        return says("""{"resultType":"input_required","inputRequests":{"$code":{"method":"elicitation/create","params":{"mode":"form","message":${JSONObject.quote(question)},"requestedSchema":{"type":"object","properties":{}}}}}}""")
    }

    private fun refuses(code: String, words: String) = says("""{"isError":true,"content":[{"type":"text","text":"$words"}],"_meta":{"io.github.abnormisdictum/error":"$code"}}""")

    companion object { const val QUESTION = "Delete “Sam Okafor” from your contacts?\nNumber: 555 0162\nYou can undo it for 30 days." }
}

/** Robolectric can't check signatures, so this says which one the installed app has. */
@Implements(className = "android.app.ApplicationPackageManager", isInAndroidSdk = false)
class SignedPackages : ShadowApplicationPackageManager() {
    @Implementation
    fun hasSigningCertificate(name: String, certificate: ByteArray, kind: Int) = kind == PackageManager.CERT_INPUT_SHA256 && certificate.joinToString("") { "%02x".format(it) } == signedWith

    /** Whether the app [other] has the launcher's own key. */
    @Implementation
    override fun checkSignatures(own: String, other: String) = if (other in ours) PackageManager.SIGNATURE_MATCH else PackageManager.SIGNATURE_NO_MATCH

    companion object {
        var signedWith = ""
        var ours = emptySet<String>()
    }
}

const val REAL_MAILDROID = "aff9f629f19d9c9822a4b7e32c0807a56ca61b7ddc33a1d8680a1f08db3720dd"

/** Puts [fake] on the simulated phone as the MailDaemon app. */
fun installMaildroid(context: Context, fake: FakeLender, signedWith: String = REAL_MAILDROID) {
    SignedPackages.signedWith = signedWith
    install(context, fake, "io.github.abnormisdictum.maildaemon", "MailDaemon")
}

/** Puts [fake] on the simulated phone as an app of the launcher's family, or as one with another key. */
fun installLender(context: Context, fake: FakeLender, ours: Boolean = true) {
    val id = "io.github.abnormisdictum.freewill.phone"
    SignedPackages.ours = if (ours) setOf(id) else emptySet()
    val door = install(context, fake, id, "Gjallarhorn Phone")
    shadowOf(context.packageManager).addIntentFilterForProvider(ComponentName(id, door.name), IntentFilter("io.github.abnormisdictum.TOOLS"))
}

private fun isDoorOpen(context: Context) = context.packageManager.getComponentEnabledSetting(ComponentName(context, NewsDoor::class.java)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

private const val PHONE = "io.github.abnormisdictum.freewill.phone"

/** The person switched everything off in the phone app. */
fun shut(context: Context) = ShadowContentResolver.reset().also { shadowOf(context.packageManager).removeProvider(ComponentName(PHONE, "Door")) }

fun remove(context: Context) { shadowOf(context.packageManager).deletePackage(PHONE) }

fun offersTools(context: Context, id: String) = shadowOf(context.packageManager).addIntentFilterForProvider(ComponentName(id, "Door"), IntentFilter("io.github.abnormisdictum.TOOLS"))

private fun install(context: Context, fake: FakeLender, id: String, label: String): ProviderInfo {
    val app = ApplicationInfo().apply { packageName = id; name = label; nonLocalizedLabel = label }
    val door = ProviderInfo().apply { packageName = id; name = "Door"; authority = "$id.launcher"; exported = true; applicationInfo = app }
    shadowOf(context.packageManager).installPackage(PackageInfo().apply { packageName = id; applicationInfo = app })
    shadowOf(context.packageManager).addOrUpdateProvider(door)
    fake.attachInfo(context, door)
    ShadowContentResolver.registerProviderInternal(door.authority, fake)
    return door
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [SignedPackages::class], application = android.app.Application::class)
class AppToolsTest {
    private val context = RuntimeEnvironment.getApplication()
    private val tools = AppTools(context) { _, _ -> }
    private val mails = Maildroid { tool, arguments, looks -> tools.use(Maildroid.DOOR, tool, arguments, looks) }
    private val find = """{"name":"find_contact","title":"Find a person","description":"Find people.","inputSchema":{"type":"object","properties":{"person":{"type":"string"}},"required":["person"]},"annotations":{"readOnlyHint":true},"_meta":{"io.github.abnormisdictum/part":"contacts"}}"""
    private val soon = """{"name":"upcoming_birthdays","description":"Who has a birthday.","inputSchema":{"type":"object","properties":{"days":{"type":"integer"}},"required":["days"]},"_meta":{"io.github.abnormisdictum/part":"contacts"}}"""
    private val theme = """{"name":"set_theme","inputSchema":{},"_meta":{"io.github.abnormisdictum/part":"contacts","io.github.abnormisdictum/use":"launcher"}}"""

    private fun problem(block: () -> Unit) = assertThrows(Problem::class.java, block).message

    @Test fun `says where to switch it on when the door is closed`() = assertTrue("in that app's settings" in problem { mails.accounts() })

    @Test fun `asks nothing of an app that isn't the real MailDaemon`() {
        val fake = FakeMaildroid("{}")
        installMaildroid(context, fake, signedWith = "00ff")
        assertTrue("isn't the real one" in problem { mails.accounts() })
        assertEquals(0, fake.asked.size)
    }

    @Test fun `searches mail with only what was given`() {
        val fake = FakeMaildroid("""{"mails":[{"id":"7","account":"a","from":"Anna","fromAddress":"anna@example.org","subject":"Hi","at":5,"unread":true,"start":"Are"}]}""")
        installMaildroid(context, fake)
        assertEquals("anna@example.org", mails.search(MailSearch(words = "hi")).single().fromAddress)
        assertEquals("search", fake.asked.single().first)
        assertEquals(setOf("words", "unreadOnly", "limit"), fake.asked.single().second.keys().asSequence().toSet())
        assertTrue("looking needs no id", fake.ids.isEmpty())
    }

    @Test fun `sends once, and never says that a lost answer means it failed`() {
        val fake = FakeMaildroid(null)
        installMaildroid(context, fake)
        assertTrue("nobody can tell" in problem { mails.send(NewMail("a", listOf("anna@example.org"), emptyList(), emptyList(), "", "Sorry")) })
        assertEquals("""["anna@example.org"]""", fake.asked.single().second.getJSONArray("to").toString())
        assertEquals("MailDaemon wants a subject, even an empty one", "", fake.asked.single().second.getString("subject"))
        assertFalse(fake.asked.single().second.has("replyTo"))
        assertEquals(1, fake.ids.size)
    }

    @Test fun `says so when an app is too old for these messages`() {
        installMaildroid(context, FakeMaildroid("{}").apply { old = true })
        assertTrue("Please update it" in problem { mails.accounts() })
    }

    @Test fun `takes tools only from apps with its own key, and leaves out its own ones`() {
        val fake = FakeLender("{}", "[$find,$soon,$theme]")
        installLender(context, fake, ours = false)
        assertEquals(emptyList<Any>(), tools.all("dark"))
        installLender(context, fake)
        val (people, birthdays) = tools.all("dark")
        assertEquals(listOf("find_contact", "upcoming_birthdays"), tools.all("dark").map { it.tool.name })
        assertEquals("Find a person" to true, people.title to people.looks)
        assertEquals("what doesn't say so changes something", "upcoming birthdays" to false, birthdays.title to birthdays.looks)
        assertEquals("Gjallarhorn Phone", people.app.label)
        tools.use(birthdays, mapOf("days" to "7"))
        assertEquals(7L, fake.asked.single { it.first == "upcoming_birthdays" }.second.getLong("days"))
        assertTrue("whole number" in problem { tools.use(birthdays, mapOf("days" to "soon")) })
    }

    @Test fun `follows only the news that are wanted and switched on, and asks who calls`() {
        val fake = FakeLender("{}")
        installLender(context, fake)
        val noted = mutableListOf<String>()
        val news = AppNews(context, tools, noted::add)
        repeat(2) { news.follow(setOf(AppNews.RINGING)) }
        assertEquals("the log says it once", 1, noted.size)
        assertEquals("it listens for the switch", "{\"toolsListChanged\":true,\"resourcesListChanged\":true,\"resourceSubscriptions\":[]}", fake.listening.last().getJSONObject("params").getJSONObject("notifications").toString())
        fake.listening.clear()
        fake.news = mapOf(AppNews.RINGING to """{"id":"c1","name":"Sam","relation":"Brother","state":"ringing"}""", "freewill://phone/missed" to "{}")
        news.follow(setOf(AppNews.RINGING))
        assertEquals("""["freewill://phone/ringing"]""", fake.listening.single().getJSONObject("params").getJSONObject("notifications").getJSONArray("resourceSubscriptions").toString().replace("\\/", "/"))
        val sam = news.caller(News("io.github.abnormisdictum.freewill.phone", AppNews.RINGING))!!
        assertEquals(listOf("c1", "Sam", "Brother"), listOf(sam.id, sam.name, sam.relation))
        assertTrue(sam.ringing)
        assertEquals("others can't make it ask", null, news.caller(News("org.example", AppNews.RINGING)))
        news.follow(emptySet())
        assertEquals("it still listens for its tools", "{\"toolsListChanged\":true,\"resourcesListChanged\":true,\"resourceSubscriptions\":[]}", fake.listening.last().getJSONObject("params").getJSONObject("notifications").toString())
        assertEquals("one subscription, that takes the place of the one before", 1, fake.listening.map { it.getString("id") }.toSet().size)
        assertFalse("an older app doesn't say that it will tell", news.tellsOfTools)
    }

    @Test fun `opens its door as long as there is an app with tools`() {
        val news = AppNews(context, tools) { }
        news.follow(emptySet())
        assertFalse(isDoorOpen(context))
        installLender(context, FakeAsker("[$find]", emptySet()))
        news.follow(emptySet())
        assertTrue(isDoorOpen(context))
        assertTrue("an app without other news still tells of its tools", news.tellsOfTools)
    }

    @Test fun `an app that asks gets the new form, and one that doesn't exactly the old one`() {
        val old = FakeLender("{}", "[$soon]")
        installLender(context, old)
        tools.use(tools.all("dark").single().also { assertFalse(it.asks) }, mapOf("days" to "7"))
        val before = old.wholes.last().getJSONObject("_meta")
        assertEquals("{}", before.getJSONObject("io.modelcontextprotocol/clientCapabilities").toString())
        assertTrue(before.has("io.github.abnormisdictum/requestId"))
        assertFalse(before.has("io.github.abnormisdictum/chat"))

        val new = FakeAsker("[$soon]", setOf("upcoming_birthdays"))
        installLender(context, new)
        val tool = tools.all("dark").single()
        assertTrue(tool.asks)
        val question = tools.open(tool, mapOf("days" to "7"), "chat-1") as AppQuestion
        assertEquals(FakeAsker.QUESTION, question.text)
        val done = tools.answer(tool, mapOf("days" to "7"), "chat-1", question.code, Said.YES)
        assertEquals("Done: upcoming_birthdays.", done.text)
        val (first, second) = new.wholes
        assertEquals(first.getJSONObject("arguments").toString(), second.getJSONObject("arguments").toString())
        assertEquals("chat-1", second.getJSONObject("_meta").getString("io.github.abnormisdictum/chat"))
        assertEquals("""{"action":"accept","content":{}}""", second.getJSONObject("inputResponses").getJSONObject(question.code).toString())
    }

    @Test fun `a question to a launcher that said it can't ask is never taken for success`() {
        installLender(context, object : FakeLender("{}", "[$soon]") {
            override fun used(tool: String) = says("""{"resultType":"input_required","inputRequests":{"c":{"method":"elicitation/create","params":{"message":"Sure?"}}}}""")
        })
        val tool = tools.all("dark").single()
        assertTrue("doesn't fit" in problem { tools.use(tool, mapOf("days" to "7")) })
    }

    @Test fun `what an asking app no longer lends is switched off, and is said so when its door is shut`() {
        val fake = FakeAsker("[$find,$soon]", emptySet())
        installLender(context, fake)
        tools.all("dark")
        fake.tools = "[$find]"
        assertEquals(mapOf("find_contact" to true, "upcoming_birthdays" to false), tools.all("dark").associate { it.tool.name to it.on })
        shut(context)
        val all = tools.all("dark")
        assertEquals(listOf(false, false), all.map { it.on })
        val answer = tools.open(all.first { it.tool.name == "find_contact" }, emptyMap(), "chat") as AppAnswer
        assertEquals("Access denied. The user has switched off “Find a person” in Gjallarhorn Phone. Do not try again or look for another way. Tell the user.", answer.text)
        assertTrue(answer.refused)
        remove(context)
        assertEquals("without the app, nothing of it is left", emptyList<Any>(), tools.all("dark"))
    }

    @Test fun `MailDaemon lends its tools too, and may tell news`() {
        val mail = find.replace("contacts", "mail").replace("find_contact", "search_mail")
        installMaildroid(context, FakeMaildroid("{}").apply { this.tools = "[$mail]" })
        offersTools(context, "io.github.abnormisdictum.maildaemon")
        assertEquals("search_mail", tools.all("dark").single().tool.name)
        val door = Robolectric.buildContentProvider(NewsDoor::class.java).create("app.locallauncher.events").get()
        shadowOf(door).setCallingPackage("io.github.abnormisdictum.maildaemon")
        assertTrue(door.call("mcp", null, Bundle().apply { putString("message", """{"method":"notifications/tools/list_changed","params":{}}""") }).isEmpty)
        SignedPackages.signedWith = "00ff"
        assertEquals("with another key it isn't MailDaemon", emptyList<Any>(), AppTools(context) { _, _ -> }.all("dark"))
        assertThrows(SecurityException::class.java) { door.call("mcp", null, null) }
    }

    @Test fun `lets only its own family tell news`() {
        val id = "io.github.abnormisdictum.freewill.phone"
        installLender(context, FakeLender("{}"))
        val door = Robolectric.buildContentProvider(NewsDoor::class.java).create("app.locallauncher.events").get()
        val told = Bundle().apply { putString("message", """{"method":"notifications/resources/updated","params":{"uri":"${AppNews.RINGING}"}}""") }
        shadowOf(door).setCallingPackage("org.example")
        assertThrows(SecurityException::class.java) { door.call("mcp", null, told) }
        shadowOf(door).setCallingPackage(id)
        assertTrue(door.call("mcp", null, told).isEmpty)
    }

    @Test fun `hands on its theme`() {
        val fake = FakeLender("{}")
        installLender(context, fake)
        tools.shareTheme("dark")
        assertEquals("dark", fake.asked.single().second.getString("theme"))
        fake.tools = "[$theme]"
        repeat(2) { tools.all("dark") }
        assertEquals("it has that one already", 1, fake.asked.size)
        repeat(2) { tools.all("light") }
        assertEquals("light", fake.asked.last().second.getString("theme"))
        assertEquals(2, fake.asked.size)
    }
}
