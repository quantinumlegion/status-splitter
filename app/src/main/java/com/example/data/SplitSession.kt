package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "split_sessions")
data class SplitSession(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val originalFileName: String,
    val originalDurationMs: Long,
    val originalSizeBytes: Long,
    val splitDurationSec: Int,
    val partsCount: Int,
    val filePathsJson: String, // Comma or semicolon-separated list of media store URI strings
    val timestamp: Long = System.currentTimeMillis()
)
