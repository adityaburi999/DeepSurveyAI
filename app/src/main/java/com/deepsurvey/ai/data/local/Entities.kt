package com.deepsurvey.ai.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ProfileCategory(val displayName: String) {
    GENERAL("General"),
    SHOPPING("Shopping"),
    ENTERTAINMENT("Entertainment"),
    TECHNOLOGY("Technology"),
    FACTUAL("Factual Info")
}

@Entity(tableName = "profile_entries")
data class ProfileEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: ProfileCategory,
    val key: String,
    val value: String,
    val updatedAt: Long = System.currentTimeMillis()
)

enum class LogLevel {
    INFO,
    WARN,
    ERROR,
    AI_DECISION
}

@Entity(tableName = "survey_logs")
data class SurveyLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val level: LogLevel,
    val tag: String,
    val message: String
)
