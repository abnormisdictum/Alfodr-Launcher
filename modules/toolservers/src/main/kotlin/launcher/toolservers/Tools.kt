package launcher.toolservers

import java.util.Base64
import launcher.contracts.AppAnswer
import launcher.contracts.Attachment
import launcher.contracts.ServerTool
import launcher.contracts.Tool
import launcher.contracts.ToolServer
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

private const val MOST_ABOUT = 1_000
private const val MOST_IN_TITLE = 80
private const val MOST_IN_NAME = 64
private const val MOST_LETTERS = 20_000

/** The tools of [server] in its own list of [all]. One that is not as MCP says is left out, so that it doesn't hide the others. */
internal fun toolsIn(all: JSONArray, server: ToolServer): List<ServerTool> = all.objects().mapNotNull { toolIn(it, server) }.distinctBy { it.tool.name }

/** What doesn't say that it only looks is taken to change something. */
private fun toolIn(one: JSONObject, server: ToolServer): ServerTool? {
    val name = one.words("name").ifEmpty { return null }
    val schema = one.optJSONObject("inputSchema")?.takeIf(::marksFit) ?: return null
    val title = one.words("title").ifBlank { one.optJSONObject("annotations")?.words("title").orEmpty() }.ifBlank { name.replace(Regex("[_.-]+"), " ").trim() }
    val tool = Tool(nameFor(server, name), "${server.called}: ${one.words("description").ifBlank { title }}".take(MOST_ABOUT), schema = schema.toString())
    return ServerTool(server, name, inOneLine(title), tool, one.optJSONObject("annotations")?.optBoolean("readOnlyHint") == true)
}

/** What an AI calls the tool with this [name]: models take only plain letters, digits and lines. */
private fun nameFor(server: ToolServer, name: String) = "${server.mark}__${name.replace(Regex("[^A-Za-z0-9_-]"), "_")}".take(MOST_IN_NAME)

/** A title is shown in the question before the yes, so it can't pass for more than a title. */
private fun inOneLine(title: String) = title.replace(Regex("[\\p{C}\\s]+"), " ").trim().take(MOST_IN_TITLE)

/** [values] as the server wants them by its [schema]: an AI's come as words. */
internal fun argumentsOf(schema: JSONObject, values: Map<String, String>) = JSONObject().apply {
    val inputs = schema.optJSONObject("properties") ?: JSONObject()
    values.forEach { (name, value) -> put(name, valueFor(typesOf(inputs.optJSONObject(name)), value)) }
}

/** What doesn't fit stays as it is: the server says best what is wrong with it. */
private fun valueFor(types: Set<String>, value: String): Any = when {
    value.startsWith("[") && ("array" in types || types.isEmpty()) -> parsed(value) as? JSONArray ?: value
    value.startsWith("{") && ("object" in types || types.isEmpty()) -> parsed(value) as? JSONObject ?: value
    "string" in types || types.isEmpty() -> value
    "boolean" in types && value.lowercase() in setOf("true", "false") -> value.lowercase().toBoolean()
    "integer" in types || "number" in types -> value.toLongOrNull() ?: value.toDoubleOrNull()?.takeIf { it.isFinite() } ?: value
    else -> value
}

private fun parsed(value: String): Any? = try { JSONTokener(value).nextValue() } catch (_: JSONException) { null }

/** The types that an [input] may have: one, several, or those of its alternatives. */
private fun typesOf(input: JSONObject?): Set<String> {
    if (input == null) return emptySet()
    val own = when (val type = input.opt("type")) { is String -> setOf(type); is JSONArray -> List(type.length(), type::optString).toSet(); else -> emptySet() }
    return own + listOf("anyOf", "oneOf").flatMap { input.optJSONArray(it).objects() }.flatMap(::typesOf)
}

/** What came of a tool, in words and pictures. */
internal fun answerOf(result: JSONObject): AppAnswer {
    val parts = result.optJSONArray("content").objects()
    val words = parts.mapNotNull(::wordsIn).joinToString("\n").ifBlank { result.words("structuredContent") }
    val pictures = parts.filter { it.optString("type") == "image" }.mapIndexedNotNull { index, part -> pictureIn(part, "picture-${index + 1}") }
    return AppAnswer((if (result.optBoolean("isError")) "Not done: " else "") + words.take(MOST_LETTERS).ifBlank { if (pictures.isEmpty()) "Done, without an answer." else "" }, files = pictures)
}

private fun wordsIn(part: JSONObject): String? = when (part.optString("type")) {
    "text" -> part.optString("text")
    "resource" -> part.optJSONObject("resource")?.optString("text")?.ifEmpty { null }
    "resource_link" -> "${part.optString("name")}: ${part.optString("uri")}"
    "audio" -> "(A sound, which the launcher can't pass on.)"
    else -> null
}

private fun pictureIn(part: JSONObject, name: String): Attachment? = try {
    Attachment(name, part.optString("mimeType").ifEmpty { "image/png" }, Base64.getMimeDecoder().decode(part.optString("data")))
} catch (_: IllegalArgumentException) { null }

/** What is under [key] as text; "" when it is missing or null. */
internal fun JSONObject.words(key: String): String = if (isNull(key)) "" else optString(key)

internal fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull(::optJSONObject)
