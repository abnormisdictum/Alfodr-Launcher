package launcher.backend

import launcher.contracts.Problem
import launcher.contracts.Reader
import launcher.contracts.Wire
import org.json.JSONArray
import org.json.JSONObject

/** Has the server's search model read texts; [model] is the one the person chose. */
class ServerReader(private val wire: Wire, private val model: () -> String) : Reader {

    override suspend fun read(texts: List<String>): List<FloatArray> {
        val answer = wire.json("POST", "/v1/embeddings", JSONObject().put("model", model()).put("input", JSONArray(texts)))
        val meanings = answer.optJSONArray("data").objects().sortedBy { it.optInt("index") }.map { numbers(it.optJSONArray("embedding")) }
        if (meanings.size != texts.size || meanings.any { it.isEmpty() }) throw Problem("Your server's search model didn't answer as it should. Choose another in Knowledge settings.")
        return meanings
    }

    private fun numbers(list: JSONArray?) = FloatArray(list?.length() ?: 0) { list!!.getDouble(it).toFloat() }
}
