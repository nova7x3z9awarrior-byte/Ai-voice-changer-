package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class RecordingsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val recordingsDir = File(appContext.filesDir, "recordings").apply { mkdirs() }
    private val indexFile = File(appContext.filesDir, "recordings_index.json")

    private val _recordings = MutableStateFlow<List<RecordingItem>>(emptyList())
    val recordings: StateFlow<List<RecordingItem>> = _recordings.asStateFlow()

    init {
        loadFromDisk()
    }

    fun newRecordingFile(id: String): File = File(recordingsDir, "vox_$id.wav")

    fun addRecording(item: RecordingItem) {
        val updated = listOf(item) + _recordings.value.filterNot { it.id == item.id }
        _recordings.value = updated
        persistIndex(updated)
    }

    suspend fun renameRecording(id: String, newTitle: String) = withContext(Dispatchers.IO) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return@withContext
        val updated = _recordings.value.map {
            if (it.id == id) it.copy(title = clean) else it
        }
        _recordings.value = updated
        persistIndex(updated)
    }

    suspend fun deleteRecording(id: String) = withContext(Dispatchers.IO) {
        val target = _recordings.value.firstOrNull { it.id == id }
        if (target != null) {
            runCatching { File(target.filePath).delete() }
        }
        val updated = _recordings.value.filterNot { it.id == id }
        _recordings.value = updated
        persistIndex(updated)
    }

    private fun loadFromDisk() {
        if (!indexFile.exists()) {
            _recordings.value = emptyList()
            return
        }
        runCatching {
            val raw = indexFile.readText()
            val arr = JSONArray(raw)
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val path = obj.getString("filePath")
                    if (File(path).exists()) {
                        add(
                            RecordingItem(
                                id = obj.getString("id"),
                                title = obj.getString("title"),
                                filePath = path,
                                presetId = obj.optString("presetId", "natural_studio"),
                                presetName = obj.optString("presetName", "Natural Studio"),
                                durationMs = obj.optLong("durationMs", 0L),
                                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                                aiLabel = obj.optString("aiLabel", "").takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
            }
            _recordings.value = list
        }.onFailure {
            _recordings.value = emptyList()
        }
    }

    private fun persistIndex(items: List<RecordingItem>) {
        runCatching {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("title", item.title)
                        put("filePath", item.filePath)
                        put("presetId", item.presetId)
                        put("presetName", item.presetName)
                        put("durationMs", item.durationMs)
                        put("createdAtMs", item.createdAtMs)
                        if (item.aiLabel != null) put("aiLabel", item.aiLabel)
                    }
                )
            }
            indexFile.writeText(arr.toString())
        }
    }
}
