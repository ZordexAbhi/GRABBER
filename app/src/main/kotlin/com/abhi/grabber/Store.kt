package com.abhi.grabber

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class HistoryItem(
    val name: String,
    val url: String,
    val engine: String,
    val uri: String,
    val mime: String,
    val time: Long,
)

class Store(context: Context) {
    private val p = context.getSharedPreferences("grabber", Context.MODE_PRIVATE)

    var cobaltUrl: String
        get() = p.getString("cobalt_url", "") ?: ""
        set(v) {
            p.edit().putString("cobalt_url", v).apply()
        }

    fun isEnabled(engine: String): Boolean = p.getBoolean("enabled_$engine", true)

    fun setEnabled(engine: String, on: Boolean) {
        p.edit().putBoolean("enabled_$engine", on).apply()
    }

    fun history(): List<HistoryItem> {
        val arr = try {
            JSONArray(p.getString("history", "[]") ?: "[]")
        } catch (e: Exception) {
            JSONArray()
        }
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            HistoryItem(
                name = o.getString("name"),
                url = o.getString("url"),
                engine = o.getString("engine"),
                uri = o.getString("uri"),
                mime = o.getString("mime"),
                time = o.getLong("time"),
            )
        }
    }

    fun addHistory(item: HistoryItem) = save((listOf(item) + history()).take(200))

    fun clearHistory() = save(emptyList())

    private fun save(list: List<HistoryItem>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("name", it.name)
                    .put("url", it.url)
                    .put("engine", it.engine)
                    .put("uri", it.uri)
                    .put("mime", it.mime)
                    .put("time", it.time)
            )
        }
        p.edit().putString("history", arr.toString()).apply()
    }
}
