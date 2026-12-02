package com.aaconnector.diagnostics

import android.content.Context
import com.aaconnector.connection.ConnectionSnapshot
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

/** Small persistent history of completed and active head-unit sessions. */
object ConnectionHistory {
    data class Entry(
        val startedAt: Long,
        val endedAt: Long?,
        val car: String,
        val link: String,
        val outcome: String,
        val error: String?,
    ) {
        fun summary(): String {
            val start = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(startedAt))
            val duration = endedAt?.let { " ${(it - startedAt).coerceAtLeast(0L) / 1000}s" } ?: " active"
            return "$start · $car · $link · $outcome$duration"
        }
    }

    private const val PREFS = "connection_history"
    private const val KEY = "entries"
    private const val MAX_ENTRIES = 20

    fun recordStart(context: Context, snapshot: ConnectionSnapshot, startedAt: Long = System.currentTimeMillis()) {
        val entries = read(context).toMutableList()
        if (entries.firstOrNull()?.endedAt == null) return
        entries.add(0, Entry(startedAt, null, carName(snapshot), snapshot.link.name, "streaming", null))
        write(context, entries.take(MAX_ENTRIES))
    }

    fun recordEnd(context: Context, snapshot: ConnectionSnapshot, endedAt: Long = System.currentTimeMillis()) {
        val entries = read(context).toMutableList()
        val activeIndex = entries.indexOfFirst { it.endedAt == null }
        if (activeIndex < 0) return
        val active = entries[activeIndex]
        entries[activeIndex] = active.copy(
            endedAt = endedAt,
            car = carName(snapshot).ifBlank { active.car },
            link = snapshot.link.name,
            outcome = if (snapshot.phase.name == "ERROR") "failed" else "ended",
            error = snapshot.lastError,
        )
        write(context, entries)
    }

    fun recent(context: Context): List<Entry> = read(context)

    private fun carName(snapshot: ConnectionSnapshot): String =
        snapshot.carName ?: snapshot.target?.name ?: "Head Unit"

    private fun read(context: Context): List<Entry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val json = array.optJSONObject(i) ?: return@mapNotNull null
                Entry(
                    startedAt = json.optLong("startedAt"),
                    endedAt = json.optLong("endedAt").takeUnless { it == 0L },
                    car = json.optString("car", "Head Unit"),
                    link = json.optString("link", "NONE"),
                    outcome = json.optString("outcome", "ended"),
                    error = json.optString("error").takeUnless { it.isBlank() },
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun write(context: Context, entries: List<Entry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(JSONObject().apply {
                put("startedAt", entry.startedAt)
                entry.endedAt?.let { put("endedAt", it) }
                put("car", entry.car)
                put("link", entry.link)
                put("outcome", entry.outcome)
                entry.error?.let { put("error", it) }
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, array.toString()).apply()
    }
}
