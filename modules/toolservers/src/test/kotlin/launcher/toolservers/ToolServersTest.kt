package launcher.toolservers

import kotlinx.coroutines.runBlocking
import launcher.contracts.Problem
import launcher.contracts.ServerReply
import launcher.contracts.ServerTool
import launcher.contracts.ServerWire
import launcher.contracts.ToolServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ToolServersTest {
    @get:Rule val folder = TemporaryFolder()
    private val home = ToolServer("h", "My Home", "https://home.example/api/mcp", "key", on = true)
    private val fake = FakeServer()
    private val servers by lazy { ToolServers(folder.root, fake, "1.0") }

    /** A server that speaks the newest version of MCP, or only an older one. */
    private class FakeServer(var old: Boolean = false) : ServerWire {
        val asked = mutableListOf<Pair<JSONObject, Map<String, String>>>()
        var tools = listOf("""{"name":"HassTurnOn","title":"Turn on","description":"Turns on.","inputSchema":{"type":"object","properties":{"name":{"type":"string"}}}}""", """{"name":"GetLiveContext","inputSchema":{"type":"object"},"annotations":{"readOnlyHint":true}}""")
        var answer = """"result":{"content":[{"type":"text","text":"It is on."}]}"""
        var code = 200
        var type = "application/json"
        var session = "s1"
        val methods get() = asked.map { it.first.getString("method") }

        override suspend fun <T> post(server: ToolServer, message: ByteArray, headers: Map<String, String>, read: (ServerReply) -> T): T {
            val said = JSONObject(message.decodeToString())
            asked += said to headers
            val method = said.getString("method")
            val id = said.opt("id")
            fun says(what: String) = """{"jsonrpc":"2.0","id":$id,$what}"""
            fun give(code: Int, body: String, session: String = "") = read(ServerReply(code, type, session, body.byteInputStream()))
            return when {
                code != 200 -> give(code, "no")
                old && method == "initialize" -> give(200, says(""""result":{"protocolVersion":"2025-06-18"}"""), session)
                old && headers["Mcp-Session-Id"].isNullOrEmpty() -> give(400, says(""""error":{"code":-32600,"message":"No session"}"""))
                old && headers["Mcp-Session-Id"] != session -> give(404, "")
                method == "server/discover" -> give(200, says(""""result":{"supportedVersions":["2026-07-28"]}"""))
                method == "tools/list" -> {
                    val at = said.getJSONObject("params").optString("cursor").ifEmpty { "0" }.toInt()
                    give(200, says(""""result":{"tools":[${tools.getOrElse(at) { "" }}],"nextCursor":${if (at + 1 < tools.size) "\"${at + 1}\"" else "null"}}"""))
                }
                id == null -> give(202, "")
                type == "text/event-stream" -> give(200, ": hello\n\ndata: {\"jsonrpc\":\"2.0\",\"method\":\"notifications/progress\"}\n\nevent: message\ndata: ${says(answer)}\n\ndata: never read")
                else -> give(200, says(answer))
            }
        }
    }

    private fun ask(server: ToolServer = home) = runBlocking { servers.ask(server) }

    private fun use(tool: ServerTool, vararg values: Pair<String, String>) = runBlocking { servers.use(tool, mapOf(*values)) }

    private fun problem(work: () -> Unit) = assertThrows(Problem::class.java) { work() }.message.orEmpty()

    @Test fun `gets all tools, page by page, and keeps them`() {
        val tools = ask()
        assertEquals(listOf("server/discover", "tools/list", "tools/list"), fake.methods)
        assertEquals(listOf("my_home__HassTurnOn", "my_home__GetLiveContext"), tools.map { it.tool.name })
        assertEquals(listOf("Turn on" to false, "GetLiveContext" to true), tools.map { it.title to it.looks })
        assertEquals("My Home: Turns on.", tools[0].tool.about)
        assertEquals("another start knows them without asking", tools, ToolServers(folder.root, fake, "1.0").known(home))
        servers.forget("h")
        assertEquals(emptyList<ServerTool>(), servers.known(home))
        assertEquals(0, folder.root.list()!!.size)
    }

    @Test fun `says in each message of the newest version what it is, and nothing about the phone`() {
        val tool = ask()[0]
        assertEquals("It is on.", use(tool, "name" to "Lamp").text)
        val (message, headers) = fake.asked.last()
        assertEquals("""{"name":"Lamp"}""", message.getJSONObject("params").getJSONObject("arguments").toString())
        assertEquals("""{"name":"Alfodr Launcher","version":"1.0"}""", message.getJSONObject("params").getJSONObject("_meta").getJSONObject("io.modelcontextprotocol/clientInfo").toString())
        assertEquals(mapOf("Accept" to "application/json, text/event-stream", "MCP-Protocol-Version" to "2026-07-28", "Mcp-Method" to "tools/call", "Mcp-Name" to "HassTurnOn"), headers)
        assertFalse("the key is the connection manager's business", fake.asked.any { "key" in it.second.values })
    }

    @Test fun `greets a server with an older version, and begins again when it ended the session`() {
        fake.old = true
        val tool = ask()[0]
        assertEquals(listOf("server/discover", "initialize", "notifications/initialized", "tools/list", "tools/list"), fake.methods)
        assertEquals("2025-06-18" to "s1", fake.asked.last().second.let { it["MCP-Protocol-Version"] to it["Mcp-Session-Id"] })
        fake.session = "s2"
        assertEquals("It is on.", use(tool, "name" to "Lamp").text)
        assertEquals("s2", fake.asked.last().second["Mcp-Session-Id"])
        assertEquals(2, fake.methods.count { it == "tools/call" })
    }

    @Test fun `finds the answer among events`() {
        val tool = ask()[0]
        fake.type = "text/event-stream"
        assertEquals("It is on.", use(tool).text)
    }

    @Test fun `asks for the tools once after each start, and notices when one is gone`() {
        val tool = ask()[0]
        val restarted = ToolServers(folder.root, fake, "1.0")
        fake.asked.clear()
        repeat(2) { assertEquals(tool, runBlocking { restarted.current(tool) }) }
        assertEquals(1, fake.methods.count { it == "server/discover" })
        fake.tools = fake.tools.drop(1)
        assertTrue(problem { runBlocking { ToolServers(folder.root, fake, "1.0").current(tool) } }.contains("doesn't offer that any more"))
    }

    @Test fun `says what is wrong`() {
        mapOf(401 to "didn't accept the access key", 302 to "another address", 404 to "no tool server", 500 to "ran into a problem", 418 to "can't read").forEach { (code, words) ->
            fake.code = code
            assertTrue("$code", words in problem { ask() })
        }
        assertEquals("nothing is kept of a server that never answered", 0, folder.root.list()!!.size)
        fake.code = 200
        val tool = ask()[0]
        fake.answer = """"error":{"code":-32602,"message":"No such lamp"}"""
        assertEquals("Not done: No such lamp", use(tool).text)
        fake.answer = """"result":{"isError":true,"content":[{"type":"text","text":"It is broken"}]}"""
        assertEquals("Not done: It is broken", use(tool).text)
        fake.answer = """"result":{"resultType":"input_required"}"""
        assertTrue("nothing was done" in problem { use(tool) })
        fake.answer = """"result":{"content":[]}"""
        assertEquals("Done, without an answer.", use(tool).text)
        fake.answer = """"result":{"content":[{"type":"text","text":"${"x".repeat(9_000_000)}"}]}"""
        assertTrue("too long" in problem { use(tool) })
    }

    @Test fun `takes words, pictures and links`() {
        val answer = answerOf(JSONObject("""{"content":[{"type":"text","text":"The door"},{"type":"image","mimeType":"image/jpeg","data":"aGVsbG8="},{"type":"resource_link","name":"More","uri":"https://a.b"}]}"""))
        assertEquals("The door\nMore: https://a.b", answer.text)
        assertEquals(listOf("image/jpeg" to "hello"), answer.files.map { it.type to it.content.decodeToString() })
    }

    @Test fun `gives each value the type that the server wants`() {
        val schema = JSONObject("""{"properties":{"level":{"type":"integer"},"warm":{"type":"boolean"},"areas":{"anyOf":[{"type":"string"},{"type":"array"}]},"code":{"type":"string"},"more":{"type":"object"},"half":{"type":["number","null"]}}}""")
        val got = argumentsOf(schema, mapOf("level" to "40", "warm" to "True", "areas" to """["Hall","Attic"]""", "code" to "0042", "more" to """{"a":1}""", "half" to "0.5", "other" to "x"))
        assertEquals(40L, got.get("level"))
        assertEquals(true, got.get("warm"))
        assertEquals("Attic", (got.get("areas") as JSONArray).getString(1))
        assertEquals("0042", got.get("code"))
        assertEquals(1, got.getJSONObject("more").getInt("a"))
        assertEquals(0.5, got.get("half"))
        assertEquals("x", got.get("other"))
        assertEquals("Hall", argumentsOf(schema, mapOf("areas" to "Hall")).get("areas"))
        assertEquals("not a number, so the server may complain", "lots", argumentsOf(schema, mapOf("level" to "lots")).get("level"))
    }

    @Test fun `a server can't make its tools look like something else`() {
        fun named(name: String, title: String = "") = toolsIn(JSONArray().put(JSONObject().put("name", name).put("title", title).put("inputSchema", JSONObject())), home).single()
        assertEquals("my_home__send_message", named("send_message").tool.name)
        assertEquals("my_home__a_b_c", named("a.b/c").tool.name)
        assertEquals(64, named("x".repeat(200)).tool.name.length)
        assertEquals("Look No question", named("x", "Look\n\u202e\u0000No   question").title)
        assertEquals(80, named("x", "y".repeat(500)).title.length)
        assertFalse("what it doesn't say counts as a change", named("x").looks)
        assertNotEquals(home.mark, home.copy(name = "Office").mark)
        assertEquals("server", home.copy(name = "家").mark)
    }

    @Test fun `puts inputs into headers where the server marks them, and leaves out tools with wrong marks`() {
        val schema = JSONObject("""{"properties":{"region":{"type":"string","x-mcp-header":"Region"},"deep":{"type":"object","properties":{"level":{"type":"integer","x-mcp-header":"Level"}}}}}""")
        assertEquals(mapOf("Mcp-Param-Region" to "=?base64?w4Vs?=", "Mcp-Param-Level" to "4"), mirrored(schema, JSONObject("""{"region":"Ål","deep":{"level":4}}""")))
        assertEquals(emptyMap<String, String>(), mirrored(schema, JSONObject()))
        assertTrue(marksFit(schema))
        listOf(""""x-mcp-header":"a b","type":"string"""", """"x-mcp-header":"A","type":"object"""", """"type":"array","items":{"type":"string","x-mcp-header":"A"}""").forEach { assertFalse(it, marksFit(JSONObject("""{"properties":{"one":{$it}}}"""))) }
        assertEquals("=?base64?YQpi?=", headerValue("a\nb"))
    }
}
