package launcher.apptools

import android.os.Bundle
import launcher.contracts.App
import launcher.contracts.AppAnswer
import launcher.contracts.AppQuestion
import launcher.contracts.AppReply
import launcher.contracts.AppTool
import launcher.contracts.Attachment
import launcher.contracts.Domain
import launcher.contracts.Problem
import launcher.contracts.Said
import launcher.contracts.Target
import launcher.contracts.Tool
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/* The messages of MCP, version 2026-07-28, as far as the launcher needs them: asking for the tools, and using one. An app that asks the person itself gets other messages than one that leaves that to the launcher. */

private const val VERSION = "2026-07-28"
private const val OWN = "io.github.abnormisdictum/"
private const val CAN_DO = "io.modelcontextprotocol/clientCapabilities"

/** After these, asking the same thing again only leads to the same answer. */
private val REFUSALS = setOf("off", "declined", "no_answer", "expired")

internal fun toolsRequest(launcher: String) = request("tools/list", JSONObject(), launcher)

/** For what the person has agreed to in the launcher. [once] names this one use of a tool that changes something, so that the app never does it twice. [callId] is the ringing call that it is meant for, if it is for one. */
internal fun callRequest(tool: String, arguments: JSONObject, launcher: String, once: String, callId: String = "") = request("tools/call", called(tool, arguments), launcher, marks("requestId" to once, "callId" to callId))

/** For an app that asks the person itself. [chat] is the launcher's mark for the chat, as one yes to reading may hold for all of it. */
internal fun openRequest(tool: String, arguments: JSONObject, launcher: String, chat: String) = request("tools/call", called(tool, arguments), launcher, marks("chat" to chat).put(CAN_DO, JSONObject().put("elicitation", JSONObject().put("form", JSONObject()))))

/** The same once more, now with what the person [said] to the question with this [code]. The app's own list can tell a standing yes from one that was just given. */
internal fun answerRequest(tool: String, arguments: JSONObject, launcher: String, chat: String, code: String, said: Said): JSONObject {
    val answer = when (said) {
        Said.YES, Said.STANDING -> JSONObject().put("action", "accept").put("content", JSONObject())
        Said.NO -> JSONObject().put("action", "decline")
        Said.NOTHING -> JSONObject().put("action", "cancel")
    }
    return openRequest(tool, arguments, launcher, chat).put("id", 2).apply {
        getJSONObject("params").put("inputResponses", JSONObject().put(code, answer))
        if (said == Said.STANDING) getJSONObject("params").getJSONObject("_meta").put("${OWN}standing", true)
    }
}

private fun called(tool: String, arguments: JSONObject) = JSONObject().put("name", tool).put("arguments", arguments)

/** The launcher's own additions to a message, without those that are empty. */
private fun marks(vararg marks: Pair<String, String>) = JSONObject().apply { marks.forEach { (name, value) -> if (value.isNotEmpty()) put(OWN + name, value) } }

/** [about] is what else the app has to know. */
internal fun request(method: String, params: JSONObject, launcher: String, about: JSONObject = JSONObject()): JSONObject {
    about.put("io.modelcontextprotocol/protocolVersion", VERSION).put("io.modelcontextprotocol/clientInfo", JSONObject().put("name", "Alfodr Launcher").put("version", launcher))
    if (!about.has(CAN_DO)) about.put(CAN_DO, JSONObject())
    return JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", method).put("params", params.put("_meta", about))
}

/** What [app] says in [answer], unless that is what went wrong. */
internal fun resultOf(answer: Bundle, app: String): JSONObject {
    val result = anyResultOf(answer, app)
    if (result.optBoolean("isError")) throw Problem(textOf(result).ifEmpty { "$app couldn't do that." }, secret = true)
    // The person has said yes in the launcher already, or nothing needed one.
    if (isQuestion(result)) throw Problem("$app asks for a yes in a way that doesn't fit here.")
    return result
}

/** What [app] says in [answer], when it asks the person itself: a question, what came of the tool, or in its own words why nothing did. */
internal fun replyOf(answer: Bundle, app: String, files: List<ByteArray>): AppReply {
    val result = anyResultOf(answer, app)
    if (isQuestion(result)) return questionIn(result) ?: throw Problem("$app asked something that can't be read.")
    return answerOf(result, files, refused = result.optBoolean("isError") && about(result, "error") in REFUSALS)
}

internal fun answerOf(result: JSONObject, files: List<ByteArray>, refused: Boolean = false) =
    AppAnswer(textOf(result), dataOf(result).toString(), namesOf(result, files.size).zip(files) { (name, type), content -> Attachment(name, type, content) }, refused)

private fun isQuestion(result: JSONObject) = result.optString("resultType") == "input_required"

/** The one question in [result], under its code; null when it isn't one that can be answered with yes or no. */
private fun questionIn(result: JSONObject): AppQuestion? {
    val all = result.optJSONObject("inputRequests") ?: return null
    val code = all.keys().asSequence().singleOrNull() ?: return null
    val asked = all.optJSONObject(code)?.takeIf { it.optString("method") == "elicitation/create" }?.optJSONObject("params") ?: return null
    return AppQuestion(code, asked.optString("message").trim(), target = targetIn(result)).takeIf { it.text.isNotEmpty() && asked.optString("mode", "form") == "form" }
}

/** Whom or what the question in [result] is about, if the app says so. */
private fun targetIn(result: JSONObject): Target? = result.optJSONObject("_meta")?.optJSONObject("${OWN}target")?.let { Target(it.optString("id"), it.optString("name")) }?.takeIf { it.id.isNotEmpty() && it.name.isNotEmpty() }

private fun anyResultOf(answer: Bundle, app: String): JSONObject {
    val message = answer.getString("message") ?: throw Problem("$app is too old for this launcher. Please update it.")
    val said = try { JSONObject(message) } catch (broken: JSONException) { throw Problem("$app gave an answer that can't be read.", cause = broken) }
    said.optJSONObject("error")?.let { throw Problem(problemFor(it.optInt("code"), app)) }
    return said.optJSONObject("result") ?: throw Problem("$app gave an answer that can't be read.")
}

/** What the person is told when [app] can't take a message, by the [code] of JSON-RPC and MCP. */
private fun problemFor(code: Int, app: String) = when (code) {
    -32022 -> "$app and the launcher don't fit together. Please update both."
    -32602 -> "$app doesn't offer that any more."
    else -> "$app couldn't do that."
}

internal fun textOf(result: JSONObject): String = content(result).filter { it.optString("type") == "text" }.joinToString("\n") { it.optString("text") }

internal fun dataOf(result: JSONObject): JSONObject = result.optJSONObject("structuredContent") ?: JSONObject()

/** The name and type of each of the [count] files that came with [result], in their order. */
internal fun namesOf(result: JSONObject, count: Int): List<Pair<String, String>> {
    val links = content(result).filter { it.optString("type") == "resource_link" }.associateBy { it.optString("uri") }
    return List(count) { links["fd:$it"].let { link -> link?.optString("name").orEmpty().ifEmpty { "file-${it + 1}" } to link?.optString("mimeType").orEmpty().ifEmpty { "application/octet-stream" } } }
}

private fun content(result: JSONObject) = result.optJSONArray("content").objects()

/** Whether the app with the tools in [result] can take the launcher's theme now. */
internal fun takesTheme(result: JSONObject): Boolean = result.optJSONArray("tools").objects().any { it.optString("name") == "set_theme" }

/** The tools in [result] that an AI may be told of. */
internal fun toolsIn(result: JSONObject, app: App, door: String): List<AppTool> {
    val asks = result.optJSONObject("_meta")?.optBoolean("${OWN}asks") == true
    return result.optJSONArray("tools").objects().filter { about(it, "use") != "launcher" }.mapNotNull { toolIn(it, app, door)?.copy(asks = asks) }
}

/** One tool, or null when it belongs to no part of the phone that the launcher knows. What doesn't say that it only looks is taken to change something. */
private fun toolIn(one: JSONObject, app: App, door: String): AppTool? {
    val domain = domainNamed(about(one, "part")) ?: return null
    val schema = one.optJSONObject("inputSchema") ?: JSONObject()
    val inputs = schema.optJSONObject("properties") ?: JSONObject()
    val names = inputs.keys().asSequence().toList()
    val needed = schema.optJSONArray("required").let { all -> List(all?.length() ?: 0) { all!!.optString(it) } }
    val tool = Tool(one.optString("name"), one.optString("description"), names.associateWith { inWords(inputs.getJSONObject(it)) }, names.toSet() - needed.toSet())
    return AppTool(app, door, tool, one.optString("title").ifEmpty { tool.name.replace('_', ' ') }, domain, one.optJSONObject("annotations")?.optBoolean("readOnlyHint") == true, names.associateWith { inputs.getJSONObject(it).optString("type") })
}

private fun about(thing: JSONObject, what: String) = thing.optJSONObject("_meta")?.optString(OWN + what).orEmpty()

private fun domainNamed(part: String): Domain? = if (part == "mail") Domain.EMAIL else Domain.entries.find { it.name.lowercase() == part }

/** What an AI is told about an input: the words it can choose from, or else what it means. */
private fun inWords(input: JSONObject): String = input.optJSONArray("enum")?.let { all -> List(all.length(), all::getString).joinToString(" or ") } ?: input.optString("description")

/** [values] as [tool] wants them: an AI gives words only. An app that asks the person itself also says itself what is wrong with a value. */
internal fun argumentsOf(tool: AppTool, values: Map<String, String>) = JSONObject().apply {
    values.forEach { (name, value) ->
        put(name, when (tool.kinds[name]) {
            "integer" -> value.toLongOrNull() ?: wrong(tool, value, "$name must be a whole number.")
            "number" -> value.toDoubleOrNull() ?: wrong(tool, value, "$name must be a number.")
            "boolean" -> value.lowercase() in setOf("yes", "true", "on")
            else -> value
        })
    }
}

private fun wrong(tool: AppTool, value: String, why: String): Any = if (tool.asks) value else throw Problem(why)

internal fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else List(length(), ::getJSONObject)
