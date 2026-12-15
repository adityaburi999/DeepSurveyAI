package com.deepsurvey.ai.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class Converters {
    @TypeConverter
    fun fromCategory(value: ProfileCategory): String = value.name

    @TypeConverter
    fun toCategory(value: String): ProfileCategory =
        runCatching { ProfileCategory.valueOf(value) }.getOrDefault(ProfileCategory.GENERAL)

    @TypeConverter
    fun fromLogLevel(value: LogLevel): String = value.name

    @TypeConverter
    fun toLogLevel(value: String): LogLevel =
        runCatching { LogLevel.valueOf(value) }.getOrDefault(LogLevel.INFO)
}

@Database(
    entities = [ProfileEntry::class, PendingQuestion::class, SurveyLog::class],
    version = 2,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class ProfileDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun pendingQuestionDao(): PendingQuestionDao
    abstract fun logDao(): LogDao

    companion object {
        @Volatile
        private var INSTANCE: ProfileDatabase? = null

        fun getInstance(context: Context): ProfileDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ProfileDatabase::class.java,
                    "deepsurvey_ai.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }

        val STARTER_QUESTIONS = listOf(
            PendingQuestion(
                question = "Age Range",
                category = ProfileCategory.FACTUAL,
                hint = "e.g. 25-34",
                source = "starter"
            ),
            PendingQuestion(
                question = "Gender",
                category = ProfileCategory.FACTUAL,
                hint = "e.g. Male / Female / Non-binary / Prefer not to say",
                source = "starter"
            ),
            PendingQuestion(
                question = "Country & State/Region",
                category = ProfileCategory.FACTUAL,
                hint = "e.g. India, Maharashtra",
                source = "starter"
            ),
            PendingQuestion(
                question = "Employment Status & Industry",
                category = ProfileCategory.FACTUAL,
                hint = "e.g. Full-time, Software / IT",
                source = "starter"
            ),
            PendingQuestion(
                question = "Education Level",
                category = ProfileCategory.FACTUAL,
                hint = "e.g. Bachelor's Degree",
                source = "starter"
            ),
            PendingQuestion(
                question = "Annual Household Income Range",
                category = ProfileCategory.FACTUAL,
                hint = "e.g. $50,000 - $75,000",
                source = "starter"
            ),
            PendingQuestion(
                question = "Primary Shopping Categories",
                category = ProfileCategory.SHOPPING,
                hint = "e.g. Electronics, Groceries, Apparel",
                source = "starter"
            ),
            PendingQuestion(
                question = "Online vs In-Store Shopping Preference",
                category = ProfileCategory.SHOPPING,
                hint = "e.g. Mostly online (Amazon, Flipkart)",
                source = "starter"
            ),
            PendingQuestion(
                question = "Primary Smartphone & OS",
                category = ProfileCategory.TECHNOLOGY,
                hint = "e.g. Android",
                source = "starter"
            ),
            PendingQuestion(
                question = "Favorite Streaming & Entertainment",
                category = ProfileCategory.ENTERTAINMENT,
                hint = "e.g. YouTube, Netflix, Gaming",
                source = "starter"
            )
        )
    }
}
