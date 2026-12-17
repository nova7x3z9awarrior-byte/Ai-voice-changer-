package com.example.data

data class RecordingItem(
    val id: String,
    val title: String,
    val filePath: String,
    val presetId: String,
    val presetName: String,
    val durationMs: Long,
    val createdAtMs: Long,
    val aiLabel: String? = null
)
