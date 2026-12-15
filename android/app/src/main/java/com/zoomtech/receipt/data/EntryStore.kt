package com.zoomtech.receipt.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 지출 내역을 폰 안 JSON 파일에 저장한다. */
class EntryStore(context: Context) {

    private val file = File(context.filesDir, "entries.json")

    @Synchronized
    fun load(): List<Entry> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let(::parse)
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun append(entries: List<Entry>): List<Entry> {
        val all = load() + entries
        save(all)
        return all
    }

    @Synchronized
    fun remove(id: Long): List<Entry> {
        val rest = load().filterNot { it.id == id }
        save(rest)
        return rest
    }

    @Synchronized
    fun replaceAll(entries: List<Entry>): List<Entry> {
        save(entries)
        return entries
    }

    @Synchronized
    fun nextId(): Long = (load().maxOfOrNull { it.id } ?: 0L) + 1L

    private fun save(entries: List<Entry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(JSONObject().apply {
                put("id", entry.id)
                put("date", entry.date)
                put("item", entry.item)
                put("description", entry.description)
                put("vendor", entry.vendor)
                put("amount", entry.amount)
                put("savedAt", entry.savedAt)
                put("photoHash", entry.photoHash)
            })
        }
        file.writeText(array.toString())
    }

    private fun parse(json: JSONObject) = Entry(
        id = json.optLong("id"),
        date = json.optString("date"),
        item = json.optString("item"),
        description = json.optString("description"),
        vendor = json.optString("vendor"),
        amount = json.optInt("amount"),
        savedAt = json.optLong("savedAt"),
        photoHash = json.optString("photoHash"),
    )
}
