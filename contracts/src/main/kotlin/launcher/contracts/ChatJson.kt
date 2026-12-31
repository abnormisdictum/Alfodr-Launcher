package launcher.contracts

import java.util.Base64
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Messages and tools as JSON, the way OpenAI's chat completions have them. The server and the phone's engine both read it. */

fun json(message: Message): JSONObject {
    val json = JSONObject().put("role", message.role.name.lowercase()).put("content", if (message.pictures.isEmpty()) message.text else withPictures(message))
    if (message.answers.isNotEmpty()) json.put("tool_call_id", message.answers)
    if (message.calls.isNotEmpty()) json.put("tool_calls", JSONArray(message.calls.map(::json)))
    return json
}

private fun withPictures(message: Message) = JSONArray(listOf(JSONObject().put("type", "text").put("text", message.text)) + message.pictures.map(::json))

/** The picture itself is in its address, so that nobody has to fetch it. */
private fun json(picture: Attachment) = JSONObject().put("type", "image_url")
    .put("image_url", JSONObject().put("url", "data:${picture.type};base64," + Base64.getEncoder().encodeToString(picture.content)))

private fun json(call: ToolCall) = JSONObject().put("id", call.id).put("type", "function")
    .put("function", JSONObject().put("name", call.tool).put("arguments", JSONObject(call.values).toString()))

fun json(tool: Tool): JSONObject = JSONObject().put("type", "function").put("function", JSONObject().put("name", tool.name).put("description", tool.about).put("parameters", if (tool.schema.isEmpty()) schemaOf(tool) else JSONObject(tool.schema)))

private fun schemaOf(tool: Tool): JSONObject {
    val inputs = JSONObject()
    tool.inputs.forEach { (name, about) -> inputs.put(name, JSONObject().put("type", "string").apply { if (about.isNotEmpty()) put("description", about) }) }
    return JSONObject().put("type", "object").put("properties", inputs).put("required", JSONArray(tool.inputs.keys - tool.optional))
}

/** The arguments a model wrote; none when it wrote something that isn't JSON, which the tool then complains about. */
fun readValues(arguments: String): Map<String, String> = try {
    val json = JSONObject(arguments.ifBlank { "{}" })
    json.keys().asSequence().filterNot(json::isNull).associateWith { json.get(it).toString() }
} catch (_: JSONException) {
    emptyMap()
}
