package com.tongdian.bijia.data

import android.content.Context
import com.tongdian.bijia.core.model.ComparisonResult
import com.tongdian.bijia.core.model.Platform
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class HistoryEntry(
    val id: String,
    val title: String,
    val createdAt: Long,
    val winner: Platform? = null,
    val meituanTotal: Double = 0.0,
    val taobaoTotal: Double = 0.0,
    val saved: Double = 0.0,
    val result: ComparisonResult = ComparisonResult(),
)

class HistoryStore(context: Context) {

    private val file = File(context.filesDir, "history.json")
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun load(): List<HistoryEntry> = runCatching {
        if (!file.exists()) emptyList() else json.decodeFromString<List<HistoryEntry>>(file.readText())
    }.getOrDefault(emptyList())

    fun saveAll(list: List<HistoryEntry>) {
        runCatching { file.writeText(json.encodeToString(list)) }
    }

    fun add(entry: HistoryEntry): List<HistoryEntry> {
        val all = (listOf(entry) + load()).take(MAX_ENTRIES)
        saveAll(all)
        return all
    }

    fun remove(id: String): List<HistoryEntry> {
        val all = load().filterNot { it.id == id }
        saveAll(all)
        return all
    }

    fun clear(): List<HistoryEntry> {
        runCatching { if (file.exists()) file.delete() }
        return emptyList()
    }

    private companion object {
        const val MAX_ENTRIES = 50
    }
}
