package launcher.apptools

import launcher.contracts.Caller
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/* The messages of MCP about things that change in other apps, which it calls resources. */

/** Names the launcher's one subscription in each app. */
private const val SUBSCRIPTION = "launcher-news"
internal const val LIST_CHANGED = "list_changed"
internal const val TOOLS_CHANGED = "tools_changed"

internal fun resourcesRequest(launcher: String) = request("resources/list", JSONObject(), launcher)

internal fun readRequest(uri: String, launcher: String) = request("resources/read", JSONObject().put("uri", uri), launcher)

/** Asks to be told of changes in [uris], when others can be had, and when the tools change. */
internal fun listenRequest(uris: List<String>, launcher: String) = request("subscriptions/listen", JSONObject().put("notifications", JSONObject().put("toolsListChanged", true).put("resourcesListChanged", true).put("resourceSubscriptions", JSONArray(uris))), launcher).put("id", SUBSCRIPTION)

/** Whether an app that got [listenRequest] says in its [answer] that it will tell when its tools change. */
internal fun tellsOfTools(answer: String): Boolean = try { JSONObject(answer).optJSONObject("params")?.optJSONObject("notifications")?.optBoolean("toolsListChanged") == true } catch (_: JSONException) { false }

/** The addresses in the answer to [resourcesRequest]. */
internal fun urisIn(result: JSONObject): List<String> = result.optJSONArray("resources").objects().map { it.optString("uri") }

/** What the launcher is told has changed: an address, [LIST_CHANGED], [TOOLS_CHANGED], or null when [message] is anything else. */
internal fun changedIn(message: String): String? {
    val said = try { JSONObject(message) } catch (_: JSONException) { return null }
    return when (said.optString("method")) {
        "notifications/resources/updated" -> said.optJSONObject("params")?.optString("uri")?.ifEmpty { null }
        "notifications/resources/list_changed" -> LIST_CHANGED
        "notifications/tools/list_changed" -> TOOLS_CHANGED
        else -> null
    }
}

/** Who calls, in the answer to [readRequest] from the app behind [door]; null when nobody does. */
internal fun callerIn(result: JSONObject, door: String): Caller? {
    val text = result.optJSONArray("contents").objects().firstOrNull()?.optString("text").orEmpty()
    val call = try { JSONObject(text) } catch (_: JSONException) { return null }
    return Caller(door, call.optString("id"), call.optString("name"), call.optString("relation"), call.optString("state") == "ringing").takeIf { it.id.isNotEmpty() }
}
