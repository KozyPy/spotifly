package com.spotifly.app.data

import android.content.Context
import org.json.JSONArray

/** Stores recent search queries (most recent first). */
class SearchHistoryStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getAll(): List<String> {
        val raw = prefs.getString(KEY_QUERIES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { q -> q.isNotBlank() } }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun add(query: String) {
        val q = query.trim()
        if (q.length < 2 || q.startsWith("http", ignoreCase = true)) return
        val list = getAll().toMutableList()
        list.removeAll { it.equals(q, ignoreCase = true) }
        list.add(0, q)
        while (list.size > MAX_ITEMS) list.removeAt(list.lastIndex)
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs.edit().putString(KEY_QUERIES, arr.toString()).apply()
    }

    fun clear() {
        prefs.edit().remove(KEY_QUERIES).apply()
    }

    companion object {
        private const val PREFS_NAME = "spotifly_search_history"
        private const val KEY_QUERIES = "queries"
        private const val MAX_ITEMS = 12
    }
}
