package launcher.apptools

import android.os.Bundle
import launcher.contracts.App
import launcher.contracts.AppTool
import launcher.contracts.Domain
import launcher.contracts.Problem
import launcher.contracts.Tool
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/* The messages of MCP, version 2026-07-28, as far as the launcher needs them: asking for the tools, and using one. */

private const val VERSION = "2026-07-28"
private const val OWN = "io.github.abnormisdictum/"

internal fun toolsRequest(launcher: String) = request("tools/list", JSONObject(), launcher)

/** [once] names this one use of a tool that changes something, so that the app never does it twice. [callId] is the ringing call that it is meant for, if it is for one. */
internal fun callRequest(tool: String, arguments: JSONObject, launcher: String, once: String, callId: String = "") = request("tools/call", JSONObject().put("name", tool).put("arguments", arguments), launcher, once, callId)

internal fun request(method: String, params: JSONObject, launcher: String, once: String = "", callId: String = ""): JSONObject {
    val about = JSONObject()
        .put("io.modelcontextprotocol/protocolVersion", VERSION)
        .put("io.modelcontextprotocol/clientInfo", JSONObject().put("name", "LocalAI Launcher").put("version", launcher))
        .put("io.modelcontextprotocol/clientCapabilities", JSONObject())
    if (once.isNotEmpty()) about.put("${OWN}requestId", once)
    if (callId.isNotEmpty()) about.put("${OWN}callId", callId)
    return JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", method).put("params", params.put("_meta", about))
}

/** What [app] says in [answer], unless that is what went wrong. */
internal fun resultOf(answer: Bundle, app: String): JSONObject {
    val message = answer.getString("message") ?: throw Problem("$app is too old for this launcher. Please update it.")
    val said = try { JSONObject(message) } catch (broken: JSONException) { throw Problem("$app gave an answer that can't be read.", cause = broken) }
    said.optJSONObject("error")?.let { throw Problem(problemFor(it.optInt("code"), app)) }
    val result = said.optJSONObject("result") ?: throw Problem("$app gave an answer that can't be read.")
    if (result.optBoolean("isError")) throw Problem(textOf(result).ifEmpty { "$app couldn't do that." }, secret = true)
    return result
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
internal fun toolsIn(result: JSONObject, app: App, door: String): List<AppTool> = result.optJSONArray("tools").objects().filter { about(it, "use") != "launcher" }.mapNotNull { toolIn(it, app, door) }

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

private fun about(tool: JSONObject, what: String) = tool.optJSONObject("_meta")?.optString(OWN + what).orEmpty()

private fun domainNamed(part: String): Domain? = if (part == "mail") Domain.EMAIL else Domain.entries.find { it.name.lowercase() == part }

/** What an AI is told about an input: the words it can choose from, or else what it means. */
private fun inWords(input: JSONObject): String = input.optJSONArray("enum")?.let { all -> List(all.length(), all::getString).joinToString(" or ") } ?: input.optString("description")

/** [values] as [tool] wants them: an AI gives words only. */
internal fun argumentsOf(tool: AppTool, values: Map<String, String>) = JSONObject().apply {
    values.forEach { (name, value) ->
        put(name, when (tool.kinds[name]) {
            "integer" -> value.toLongOrNull() ?: throw Problem("$name must be a whole number.")
            "number" -> value.toDoubleOrNull() ?: throw Problem("$name must be a number.")
            "boolean" -> value.lowercase() in setOf("yes", "true", "on")
            else -> value
        })
    }
}

internal fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else List(length(), ::getJSONObject)
