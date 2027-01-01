package launcher.backend

import java.io.InputStream
import kotlinx.coroutines.runBlocking
import launcher.contracts.Attachment
import launcher.contracts.Line
import launcher.contracts.Message
import launcher.contracts.Model
import launcher.contracts.Passage
import launcher.contracts.Problem
import launcher.contracts.Refused
import launcher.contracts.Role
import launcher.contracts.ServerVoice
import launcher.contracts.Sound
import launcher.contracts.Thought
import launcher.contracts.Tool
import launcher.contracts.ToolCall
import launcher.contracts.Use
import launcher.contracts.WebRequest
import launcher.contracts.Wire
import launcher.contracts.firstFor
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** A server with fixed answers, by "METHOD path". */
private class FakeWire(private val answers: Map<String, ByteArray>) : Wire {
    val sent = mutableListOf<Pair<String, String>>()

    override suspend fun <T> send(request: WebRequest, read: (InputStream) -> T): T {
        val key = "${request.method} ${request.path}"
        sent += key to request.body?.toString(Charsets.ISO_8859_1).orEmpty()
        return read((answers[key] ?: throw Refused(404, "")).inputStream())
    }
}

private fun wire(vararg answers: Pair<String, String>) = FakeWire(answers.associate { (key, text) -> key to text.toByteArray() })

class BackendTest {
    private val models = { Models("llama", "whisper", "piper", "amy") }

    private fun stream(vararg deltas: String, finish: String = "stop") =
        deltas.joinToString("") { "data: {\"choices\":[{\"delta\":$it}]}\n\n" } + "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"$finish\"}]}\n\ndata: [DONE]\n\n"

    @Test fun `puts a streamed answer together`() = runBlocking {
        val heard = mutableListOf<String>()
        val wire = wire("POST /v1/chat/completions" to stream("""{"content":"Hel"}""", """{"content":"lo"}"""))
        assertEquals(Message(Role.ASSISTANT, "Hello"), ServerMind(wire, models).answer(listOf(Message(Role.USER, "Hi")), emptyList(), onWords = heard::add))
        assertEquals(listOf("Hel", "Hello"), heard)
        assertEquals("llama", JSONObject(wire.sent.single().second).getString("model"))
    }

    @Test fun `puts a tool call together from its pieces`() = runBlocking {
        val wire = wire("POST /v1/chat/completions" to stream(
            """{"tool_calls":[{"index":0,"id":"a","function":{"name":"timer","arguments":"{\"sec"}}]}""",
            """{"tool_calls":[{"index":0,"function":{"arguments":"onds\":540}"}}]}""", finish = "tool_calls",
        ))
        val tool = Tool("timer", "Sets a timer", mapOf("seconds" to "How long", "label" to "Its name"), setOf("label"))
        assertEquals(listOf(ToolCall("a", "timer", mapOf("seconds" to "540"))), ServerMind(wire, models).answer(emptyList(), listOf(tool)).calls)
        val function = JSONObject(wire.sent.single().second).getJSONArray("tools").getJSONObject(0).getJSONObject("function")
        assertEquals("[\"seconds\"]", function.getJSONObject("parameters").getJSONArray("required").toString())
    }

    @Test fun `a broken tool call keeps its name and loses its values`() = runBlocking {
        val wire = wire("POST /v1/chat/completions" to stream("""{"tool_calls":[{"index":0,"function":{"name":"timer","arguments":"{oops"}}]}"""))
        assertEquals(ToolCall("call_0", "timer", emptyMap()), ServerMind(wire, models).answer(emptyList(), emptyList()).calls.single())
    }

    @Test fun `an answer that stops halfway is a dropped connection`() {
        val wire = wire("POST /v1/chat/completions" to "data: {\"choices\":[{\"delta\":{\"content\":\"Hal\"}}]}\n\n")
        assertTrue(assertThrows(Problem::class.java) { runBlocking { ServerMind(wire, models).answer(emptyList(), emptyList()) } }.unreachable)
    }

    @Test fun `leaves out what a model thinks`() {
        assertEquals("Yes.", withoutThoughts("<think>hm</think>\n\nYes."))
        assertEquals("", withoutThoughts("<think>still thinking"))
    }

    @Test fun `tells what a model thinks, apart from its answer`() = runBlocking {
        for (answer in listOf(stream("""{"reasoning":"Two and "}""", """{"reasoning":"two."}""", """{"content":"Four."}"""), stream("""{"content":"<think>Two and two."}""", """{"content":"</think>Four."}"""))) {
            val thoughts = mutableListOf<List<Thought>>()
            assertEquals("Four.", ServerMind(wire("POST /v1/chat/completions" to answer), models).answer(emptyList(), emptyList(), thoughts::add).text)
            assertEquals(listOf(Thought("Two and two.")), thoughts.last())
        }
    }

    @Test fun `a model that thinks without end is asked once more not to think`() = runBlocking {
        val endless = stream(*Array(50) { """{"reasoning":"${"Wait, or maybe not. ".repeat(5)}"}""" })
        val asked = mutableListOf<JSONObject>()
        fun mind(vararg answers: String) = ServerMind(object : Wire {
            override suspend fun <T> send(request: WebRequest, read: (InputStream) -> T): T = read(answers[asked.size].byteInputStream()).also { asked += JSONObject(request.body!!.decodeToString()) }
        }, models)
        assertEquals("Four.", mind(endless, stream("""{"content":"Four."}""")).answer(emptyList(), emptyList()).text)
        assertEquals(listOf("", "none"), asked.map { it.optString("reasoning_effort") })
        asked.clear()
        assertTrue(assertThrows(Problem::class.java) { runBlocking { mind(endless, endless).answer(emptyList(), emptyList()) } }.message.startsWith("The AI kept thinking"))
        asked.clear()
        assertEquals("long thoughts with an answer after them are cut, but not once the answer has begun", "Four.", mind(stream("""{"content":"Four."}""", """{"reasoning":"${"x".repeat(5_000)}"}""")).answer(emptyList(), emptyList()).text)
    }

    @Test fun `sends speech as a WAV file and reads the language`() = runBlocking {
        val wire = wire("POST /v1/audio/transcriptions" to """{"text":" Hola. ","language":"es"}""")
        val heard = ServerMind(wire, models).hear(Sound(floatArrayOf(0f, 1f), 16_000))
        assertEquals("Hola. es", "${heard.text} ${heard.language}")
        assertTrue("name=\"model\"\r\n\r\nwhisper\r\n" in wire.sent.single().second)
    }

    @Test fun `reads the voice it gets`() = runBlocking {
        val wire = FakeWire(mapOf("POST /v1/audio/speech" to encodeWav(Sound(floatArrayOf(0f, 0.5f, -0.5f), 22_050))))
        val sound = spoken(ServerMind(wire, models)).single()
        assertEquals(22_050, sound.rate)
        assertArrayEquals(floatArrayOf(0f, 0.5f, -0.5f), sound.samples, 0.001f)
        val asked = JSONObject(wire.sent.single().second)
        assertEquals("amy true", "${asked.getString("voice")} ${asked.getBoolean("stream")}")
    }

    private suspend fun spoken(mind: ServerMind) = mutableListOf<Sound>().also { mind.speak("Hi", it::add) }

    @Test fun `plays the voice while it is still being made`() {
        // As Qwen3-TTS sends it: the sizes are unknown, and the sound comes bit by bit.
        val file = encodeWav(Sound(FloatArray(4_800) { 0.5f }, 24_000)).also { it.fill(-1, 40, 44) }
        val heard = mutableListOf<Int>()
        val slow = object : InputStream() {
            var at = 0
            override fun read() = error("reads in pieces")
            override fun read(to: ByteArray, from: Int, count: Int): Int {
                if (at == file.size) assertEquals("the first piece is out before the end", listOf(2_400, 2_400), heard)
                val some = minOf(count, 1_001, file.size - at)
                if (some == 0) return -1
                file.copyInto(to, from, at, at + some)
                at += some
                return some
            }
        }
        readWav(slow) { heard += it.samples.size }
        assertEquals(listOf(2_400, 2_400), heard)
    }

    @Test fun `what follows the sound in a file is not played`() {
        val heard = mutableListOf<Sound>()
        readWav((encodeWav(Sound(floatArrayOf(0f, 0.5f), 16_000)) + "LISTmade by someone".toByteArray()).inputStream(), heard::add)
        assertEquals(2, heard.single().samples.size)
    }

    @Test fun `a voice that can't stream is asked for all of its sound, and so from then on`() = runBlocking {
        val asked = mutableListOf<Boolean>()
        val wire = object : Wire {
            override suspend fun <T> send(request: WebRequest, read: (InputStream) -> T): T {
                val stream = JSONObject(request.body!!.decodeToString()).getBoolean("stream").also(asked::add)
                if (stream) throw Refused(500, "unimplemented")
                return read(encodeWav(Sound(floatArrayOf(0.5f), 16_000)).inputStream())
            }
        }
        val mind = ServerMind(wire, models)
        repeat(2) { assertEquals(1, spoken(mind).size) }
        assertEquals(listOf(true, false, false), asked)
    }

    /** As LocalAI sends it when its voice model crashes after the answer began. */
    private fun crashed(vararg samples: Float) = encodeWav(Sound(samples, 24_000)).also { it.fill(-1, 40, 44) } +
        """{"error":{"code":500,"message":"rpc error: code = Unavailable desc = error reading from server: EOF","type":""}}""".plus("\n").toByteArray()

    @Test fun `an error in the place of sound is told, not played`() {
        for (before in listOf(floatArrayOf(), FloatArray(100) { 0.5f })) {
            val told = assertThrows(Problem::class.java) { readWav(crashed(*before).inputStream()) { error("nothing to play") } }
            assertEquals("The server's voice model failed: rpc error: code = Unavailable desc = error reading from server: EOF", told.message)
        }
    }

    @Test fun `a voice that crashes while it streams is asked for all of its sound`() = runBlocking {
        val wire = object : Wire {
            override suspend fun <T> send(request: WebRequest, read: (InputStream) -> T): T =
                read((if (JSONObject(request.body!!.decodeToString()).getBoolean("stream")) crashed() else encodeWav(Sound(floatArrayOf(0.5f), 16_000))).inputStream())
        }
        assertEquals(0.5f, spoken(ServerMind(wire, models)).single().samples.single(), 0.001f)
    }

    @Test fun `a server that is away is not asked twice`() {
        var asked = 0
        val wire = object : Wire { override suspend fun <T> send(request: WebRequest, read: (InputStream) -> T): T { asked++; throw Problem("away", unreachable = true) } }
        assertThrows(Problem::class.java) { runBlocking { spoken(ServerMind(wire, models)) } }
        assertEquals(1, asked)
    }

    @Test fun `sound that isn't WAV, or has no sound, is a problem in words`() {
        listOf("ID3 something else".toByteArray(), ByteArray(0), encodeWav(Sound(FloatArray(0), 16_000))).forEach { file ->
            assertThrows(Problem::class.java) { readWav(file.inputStream()) { } }
        }
    }

    @Test fun `a model that was not chosen says where to choose it`() {
        val problem = assertThrows(Problem::class.java) { runBlocking { spoken(ServerMind(wire()) { Models("", "", "") }) } }
        assertTrue("voice model" in problem.message)
    }

    @Test fun `lists models with their uses`() = runBlocking {
        val wire = wire("GET /api/models/capabilities" to """{"data":[{"id":"a","capabilities":["FLAG_CHAT","FLAG_VISION"]},{"id":"b","capabilities":["FLAG_TTS"],"disabled":true}]}""")
        assertEquals(listOf(Model("a", setOf(Use.CHAT))), Library(wire).models())
    }

    @Test fun `lists the voices that the server names, if it names any`() = runBlocking {
        val wire = wire(
            "GET /v1/audio/voices" to """{"data":[{"model":"qwen","voices":[{"name":"serena","gender":"female"},{"name":"aiden"}]}]}""",
            "GET /api/voice-profiles" to """{"data":[{"id":"v","name":"Ana","voice":"localai://voice-profiles/v"}]}""",
        )
        assertEquals(listOf(ServerVoice("serena", "serena (female)", "qwen"), ServerVoice("aiden", "aiden", "qwen"), ServerVoice("localai://voice-profiles/v", "Ana")), Library(wire).voices(emptyList()))
        assertEquals(emptyList<ServerVoice>(), Library(wire()).voices(emptyList()))
    }

    @Test fun `names the voices of a model that is silent without one`() = runBlocking {
        val voices = Library(wire()).voices(listOf(Model("Qwen3-TTS-CPP-CustomVoice", setOf(Use.SPEAK)), Model("omnivoice", setOf(Use.SPEAK))))
        assertEquals("serena", voices.firstFor("Qwen3-TTS-CPP-CustomVoice"))
        assertEquals("", voices.firstFor("omnivoice"))
    }

    @Test fun `a voice that gives a header and no sound is a problem that says what to do`() {
        // As Qwen3-TTS CustomVoice answers a request without a voice.
        val wire = object : Wire {
            override suspend fun <T> send(request: WebRequest, read: (InputStream) -> T): T {
                if (!JSONObject(request.body!!.decodeToString()).getBoolean("stream")) throw Refused(500, """{"error":{"message":"synthesis failed"}}""")
                return read(encodeWav(Sound(FloatArray(0), 24_000)).also { it.fill(-1, 40, 44) }.inputStream())
            }
        }
        val problem = assertThrows(Problem::class.java) { runBlocking { spoken(ServerMind(wire, models)) } }
        assertTrue(problem.message, "name of a voice" in problem.message && "synthesis failed" in problem.message)
    }

    @Test fun `finds the Launcher project again after it was renamed`() = runBlocking {
        val wire = wire("GET /api/chats/projects" to """{"projects":[{"id":"p1","name":"My phone"},{"id":"p2","name":"Launcher"}]}""")
        assertEquals("p1", Library(wire).project("p1"))
        assertEquals("p2", Library(wire).project(""))
    }

    @Test fun `makes the Launcher project when there is none`() = runBlocking {
        val wire = wire("GET /api/chats/projects" to """{"projects":[]}""", "POST /api/chats/projects" to """{"id":"new"}""")
        assertEquals("new", Library(wire).project("gone"))
    }

    @Test fun `sends pictures inside the message, and words alone as they are`() {
        val messages = chatRequest("m", listOf(Message(Role.USER, "Hi"), Message(Role.USER, "Look", pictures = listOf(Attachment("a.jpg", "image/jpeg", "cat".toByteArray())))), emptyList()).getJSONArray("messages")
        assertEquals("Hi", messages.getJSONObject(0).getString("content"))
        val parts = messages.getJSONObject(1).getJSONArray("content")
        assertEquals(listOf("text", "image_url"), listOf(0, 1).map { parts.getJSONObject(it).getString("type") })
        assertEquals("data:image/jpeg;base64,Y2F0", parts.getJSONObject(1).getJSONObject("image_url").getString("url"))
    }

    @Test fun `copies a chat and puts it in the project`() = runBlocking {
        val wire = wire("POST /api/chats/import" to """{"id":"c9"}""", "PUT /api/chats/c9/project" to "{}")
        val library = Library(wire)
        library.moveChat(library.importChat(listOf(Line(true, "When is it?", 0), Line(false, "Now.", 1000)), "llama"), "p1")
        val file = JSONObject(wire.sent[0].second).getJSONObject("chat")
        assertEquals("When is it?", file.getString("title"))
        assertEquals("""{"at":"1970-01-01T00:00:01Z","role":"assistant","text":"Now."}""", file.getJSONArray("messages").getJSONObject(1).let { JSONObject(it.toString()).toSortedText() })
        assertEquals("""{"project_id":"p1"}""", wire.sent[1].second)
    }

    @Test fun `knows whether someone went on with a chat, or deleted it`() = runBlocking {
        val wire = wire("GET /api/chats/same" to """{"created":"2026-12-25T08:00:00Z","updated":"2026-12-25T08:00:00Z"}""", "GET /api/chats/longer" to """{"created":"2026-12-25T08:00:00Z","updated":"2026-12-25T09:00:00Z"}""", "GET /api/chats/odd" to "{}", "GET /api/chats/busy" to """{"created":"1","updated":"1","running":true}""")
        assertEquals(listOf(true, false, false, false, false), listOf("same", "longer", "odd", "gone", "busy").map { Library(wire).isUntouched(it) })
        Library(wire).deleteChat("gone")
    }

    private fun JSONObject.toSortedText() = keys().asSequence().sorted().joinToString(",", "{", "}") { "\"$it\":\"${getString(it)}\"" }

    @Test fun `searches every collection`() = runBlocking {
        val wire = wire("GET /api/collections" to """{"collections":["House papers"]}""",
            "POST /api/collections/House%20papers/search" to """{"results":[{"content":"By 14 February","metadata":{"filename":"Boiler.pdf"}}]}""")
        assertEquals(listOf(Passage("By 14 February", "Boiler.pdf")), Library(wire).search("boiler"))
        assertEquals(emptyList<Passage>(), Library(wire).search("boiler", without = setOf("House papers")))
    }

    @Test fun `says what the server's refusals mean`() {
        assertTrue("API key" in inWords(Refused(401, "")))
        assertTrue("out of memory" in inWords(Refused(500, """{"error":{"message":"out of memory"}}""")))
    }

    @Test fun `has the search model read several texts at once, and puts the answers in order`() = runBlocking {
        val wire = wire("POST /v1/embeddings" to """{"data":[{"index":1,"embedding":[0.5,-1]},{"index":0,"embedding":[1,2]}]}""")
        val meanings = ServerReader(wire) { "granite" }.read(listOf("a", "b"))
        assertEquals(listOf(listOf(1f, 2f), listOf(0.5f, -1f)), meanings.map { it.toList() })
        assertEquals("granite", JSONObject(wire.sent.single().second).getString("model"))
        assertThrows(Problem::class.java) { runBlocking { ServerReader(wire) { "granite" }.read(listOf("only one")) } }
        Unit
    }
}
