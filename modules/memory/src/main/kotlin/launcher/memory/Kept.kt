package launcher.memory

import launcher.contracts.Note
import launcher.contracts.Source
import org.json.JSONArray
import org.json.JSONObject

/** All that is in the file: the notes, and what the server's [project] had when both were last the same. */
internal data class Kept(val notes: List<Note> = emptyList(), val onServer: Set<String> = emptySet(), val project: String = "", val waits: Boolean = false) {

    fun toJson(): String = JSONObject().put("notes", JSONArray(notes.map(::json))).put("onServer", JSONArray(onServer)).put("project", project).put("waits", waits).toString()

    companion object {
        fun from(text: String): Kept = JSONObject(text).run {
            val notes = getJSONArray("notes")
            val lines = getJSONArray("onServer")
            Kept((0 until notes.length()).map(notes::getJSONObject).map(::note), (0 until lines.length()).map(lines::getString).toSet(), getString("project"), getBoolean("waits"))
        }

        private fun json(note: Note) = JSONObject().put("id", note.id).put("text", note.text).put("at", note.at).put("source", note.source.name).put("before", note.before).put("onlyFor", note.onlyFor)

        private fun note(json: JSONObject) = Note(json.getString("id"), json.getString("text"), json.getLong("at"), Source.valueOf(json.getString("source")), json.getString("before"), json.getString("onlyFor"))
    }
}
