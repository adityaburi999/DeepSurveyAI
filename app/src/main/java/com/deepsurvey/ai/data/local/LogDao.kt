package com.deepsurvey.ai.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LogDao {
    @Query("SELECT * FROM survey_logs ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<SurveyLog>>

    @Query("SELECT * FROM survey_logs WHERE level = 'ERROR' ORDER BY timestamp DESC LIMIT :limit")
    fun observeErrors(limit: Int = 50): Flow<List<SurveyLog>>

    @Insert
    suspend fun insert(log: SurveyLog)

    @Query("DELETE FROM survey_logs")
    suspend fun clearAll()

    @Query("DELETE FROM survey_logs WHERE timestamp < :cutoffMillis")
    suspend fun deleteOlderThan(cutoffMillis: Long)
}
