package com.mitra.assistant.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local-only conversation history store. Never transmitted off-device and
 * bounded to [MAX_ENTRIES] items. Users can clear it anytime.
 */
class ConversationRepository(context: Context) {

    private val historyFile = File(context.applicationContext.filesDir, "mitra_history.json")

    fun load(): List<ConversationEntry> {
        if (!historyFile.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(historyFile.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val role = MessageRole.entries.firstOrNull {
                        it.name == obj.optString("role")
                    } ?: MessageRole.SYSTEM
                    val lang = SpokenLanguage.entries.firstOrNull {
                        it.name == obj.optString("language")
                    } ?: SpokenLanguage.ENGLISH
                    add(
                        ConversationEntry(
                            id = obj.optString("id"),
                            role = role,
                            text = obj.optString("text"),
                            language = lang,
                            timestampMs = obj.optLong("timestampMs", System.currentTimeMillis()),
                            actionSummary = obj.optString("actionSummary").takeIf { it.isNotBlank() },
                            isDryRun = obj.optBoolean("isDryRun", false),
                            isError = obj.optBoolean("isError", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun save(entries: List<ConversationEntry>) {
        runCatching {
            val trimmed = entries.takeLast(MAX_ENTRIES)
            val array = JSONArray()
            for (entry in trimmed) {
                val obj = JSONObject().apply {
                    put("id", entry.id)
                    put("role", entry.role.name)
                    put("text", entry.text)
                    put("language", entry.language.name)
                    put("timestampMs", entry.timestampMs)
                    if (entry.actionSummary != null) put("actionSummary", entry.actionSummary)
                    put("isDryRun", entry.isDryRun)
                    put("isError", entry.isError)
                }
                array.put(obj)
            }
            historyFile.writeText(array.toString())
        }
    }

    fun clear() {
        runCatching {
            if (historyFile.exists()) historyFile.delete()
        }
    }

    companion object {
        const val MAX_ENTRIES = 80
    }
}
