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
    entities = [ProfileEntry::class, SurveyLog::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class ProfileDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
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
                ).build().also { INSTANCE = it }
            }
        }
    }
}
