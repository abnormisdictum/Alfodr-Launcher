package launcher.toolservers

import java.util.Base64
import org.json.JSONObject

/* Some servers want to see the values of certain inputs in the headers too: https://modelcontextprotocol.io/specification/2026-07-28/basic/transports/streamable-http#custom-headers-from-tool-parameters */

private const val MARK = "x-mcp-header"
private val NAME = Regex("[!#$%&'*+.^_`|~0-9A-Za-z-]+")
private val PLAIN = Regex("[!-~]([ -~]*[!-~])?")
private val PACKED = Regex("=\\?base64\\?.*\\?=")

/** An input that also goes into a header: the [path] to it in the inputs, and the header's [name]. */
private class Mirrored(val path: List<String>, val name: String, val type: String)

/** [value] as it may stand in a header. */
internal fun headerValue(value: String) = if (PLAIN.matches(value) && !PACKED.matches(value)) value else "=?base64?${Base64.getEncoder().encodeToString(value.toByteArray())}?="

/** The headers for a tool with this [schema], from the [values] that it is called with. */
internal fun mirrored(schema: JSONObject, values: JSONObject): Map<String, String> = markedIn(schema).mapNotNull { input ->
    val holder = input.path.dropLast(1).fold(values as JSONObject?) { at, step -> at?.optJSONObject(step) }
    holder?.opt(input.path.last())?.takeIf { it != JSONObject.NULL }?.let { "Mcp-Param-${input.name}" to headerValue(it.toString()) }
}.toMap()

/** Whether the marks in [schema] are as they must be. A tool with others may not be used. */
internal fun marksFit(schema: JSONObject): Boolean {
    val marked = markedIn(schema)
    // A mark that isn't found on the way through the properties stands where none may be.
    return marked.size == Regex("\"$MARK\"\\s*:").findAll(schema.toString()).count() && marked.all { NAME.matches(it.name) && it.type in setOf("string", "integer", "boolean") } && marked.distinctBy { it.name.lowercase() }.size == marked.size
}

private fun markedIn(schema: JSONObject, path: List<String> = emptyList()): List<Mirrored> {
    val inputs = schema.optJSONObject("properties") ?: return emptyList()
    return inputs.keys().asSequence().toList().flatMap { name ->
        val input = inputs.optJSONObject(name) ?: return@flatMap emptyList()
        listOfNotNull(if (input.has(MARK)) Mirrored(path + name, input.optString(MARK), input.optString("type")) else null) + markedIn(input, path + name)
    }
}
