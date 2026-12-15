package com.deepsurvey.ai.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingQuestionDao {
    @Query("SELECT * FROM pending_questions ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PendingQuestion>>

    @Query("SELECT COUNT(*) FROM pending_questions")
    suspend fun count(): Int

    @Query("SELECT EXISTS(SELECT 1 FROM pending_questions WHERE question = :question LIMIT 1)")
    suspend fun existsByQuestion(question: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: PendingQuestion): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<PendingQuestion>)

    @Delete
    suspend fun delete(item: PendingQuestion)

    @Query("DELETE FROM pending_questions")
    suspend fun clearAll()
}
