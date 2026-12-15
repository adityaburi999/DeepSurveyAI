package com.deepsurvey.ai.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ProfileCategory(val displayName: String) {
    GENERAL("General"),
    SHOPPING("Shopping"),
    ENTERTAINMENT("Entertainment"),
    TECHNOLOGY("Technology"),
    FACTUAL("Factual Info")
}

@Immutable
@Entity(tableName = "profile_entries")
data class ProfileEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: ProfileCategory,
    val key: String,
    val value: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Immutable
@Entity(tableName = "pending_questions")
data class PendingQuestion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val question: String,
    val category: ProfileCategory = ProfileCategory.GENERAL,
    val hint: String = "",
    val source: String = "starter", // "starter" or "survey"
    val createdAt: Long = System.currentTimeMillis()
)

enum class LogLevel {
    INFO,
    WARN,
    ERROR,
    AI_DECISION
}

@Immutable
@Entity(tableName = "survey_logs")
data class SurveyLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val level: LogLevel,
    val tag: String,
    val message: String
)
